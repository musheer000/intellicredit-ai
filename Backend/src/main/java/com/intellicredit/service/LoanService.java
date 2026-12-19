package com.intellicredit.service;

import com.intellicredit.domain.AuditLog;
import com.intellicredit.domain.LoanApplication;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.domain.User;
import com.intellicredit.dto.LoanDtos.*;
import com.intellicredit.kafka.LoanEvent;
import com.intellicredit.kafka.LoanEventProducer;
import com.intellicredit.repository.AuditLogRepository;
import com.intellicredit.repository.LoanApplicationRepository;
import com.intellicredit.repository.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {

    private final LoanApplicationRepository loanRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final LoanEventProducer eventProducer;
    private final CreditScoringEngine creditScoringEngine;
    private final FraudDetectionEngine fraudDetectionEngine;
    private MeterRegistry meterRegistry;

    @Autowired(required = false)
    public void setMeterRegistry(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
    }

    public LoanService(
            LoanApplicationRepository loanRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            LoanEventProducer eventProducer,
            CreditScoringEngine creditScoringEngine,
            FraudDetectionEngine fraudDetectionEngine) {
        this.loanRepository = loanRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.eventProducer = eventProducer;
        this.creditScoringEngine = creditScoringEngine;
        this.fraudDetectionEngine = fraudDetectionEngine;
    }

    @Transactional
    public LoanResponse createLoan(CreateLoanRequest request, String applicantEmail) {
        User applicant = userRepository.findByEmail(applicantEmail)
                .orElseThrow(() -> new IllegalArgumentException("Applicant not found: " + applicantEmail));

        LoanApplication loan = new LoanApplication(
                applicant,
                request.requestedAmount(),
                request.termMonths(),
                request.loanPurpose(),
                request.annualIncome(),
                request.creditScore(),
                request.documentText()
        );
        CreditScoringEngine.CreditAssessment assessment = creditScoringEngine.evaluate(
                request.requestedAmount(),
                request.termMonths(),
                request.loanPurpose(),
                request.annualIncome(),
                request.creditScore()
        );
        loan.setIntelliScore(assessment.intelliScore());
        loan.setRiskGrade(assessment.riskGrade());
        loan.setEstimatedDtiPercent(assessment.estimatedDtiPercent());
        loan.setRecommendedApr(assessment.recommendedApr());
        loan.setRecommendation(assessment.recommendation());
        FraudDetectionEngine.FraudAssessment fraud = fraudDetectionEngine.inspect(
                applicantEmail,
                request.requestedAmount(),
                request.annualIncome(),
                request.creditScore(),
                assessment.estimatedDtiPercent(),
                request.documentText()
        );
        loan.setFraudRiskScore(fraud.fraudRiskScore());
        loan.setFraudVerdict(fraud.fraudVerdict());
        loan.setFraudFlags(fraud.fraudFlags());
        loan = loanRepository.save(loan);

        auditLogRepository.save(new AuditLog(
                loan.getId(),
                applicantEmail,
                "LOAN_SUBMITTED",
                "Submitted loan request for $" + request.requestedAmount()
        ));

        eventProducer.publishLoanEvent(new LoanEvent(
                loan.getId(), "LOAN_SUBMITTED", loan.getStatus(), applicantEmail,
                "New loan application submitted (IntelliScore " + loan.getIntelliScore() + ", Fraud: " + loan.getFraudVerdict() + ")",
                Instant.now()
        ));

        if ("HIGH_FRAUD_RISK".equals(loan.getFraudVerdict())) {
            if (meterRegistry != null) meterRegistry.counter("intellicredit.fraud.alerts").increment();
            eventProducer.publishLoanEvent(new LoanEvent(
                    loan.getId(), "FRAUD_ALERT", loan.getStatus(), applicantEmail,
                    "High fraud risk detected: " + loan.getFraudFlags(), Instant.now()
            ));
        }
        if (meterRegistry != null) meterRegistry.counter("intellicredit.loans.created").increment();

        if (request.documentText() != null && !request.documentText().isBlank()) {
            eventProducer.publishDocumentVerification(new LoanEvent(
                    loan.getId(), "DOCUMENT_VERIFICATION_REQUESTED", loan.getStatus(), applicantEmail,
                    "Queued uploaded supporting document for verification", Instant.now()
            ));
        }

        return toResponse(loan);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "loans", key = "#id")
    public LoanResponse getLoanById(Long id) {
        LoanApplication loan = loanRepository.findByIdWithUsers(id)
                .orElseThrow(() -> new IllegalArgumentException("Loan application not found: " + id));
        return toResponse(loan);
    }

    @Transactional(readOnly = true)
    public LoanResponse getLoanByIdForActor(Long id, Authentication auth) {
        LoanResponse loan = getLoanById(id);
        enforceLoanAccess(loan, auth);
        return loan;
    }

    @Transactional(readOnly = true)
    public Page<LoanResponse> listLoans(LoanStatus status, Pageable pageable) {
        Page<LoanApplication> page = status != null
                ? loanRepository.findByStatus(status, pageable)
                : loanRepository.findAllWithUsers(pageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<LoanResponse> listMyLoans(String applicantEmail, Pageable pageable) {
        User applicant = userRepository.findByEmail(applicantEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + applicantEmail));
        return loanRepository.findByApplicantId(applicant.getId(), pageable).map(this::toResponse);
    }

    @Transactional
    @CacheEvict(value = "loans", key = "#loanId")
    public LoanResponse assignOfficer(Long loanId, Long officerId, String actorEmail) {
        LoanApplication loan = loanRepository.findByIdWithUsers(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        User officer = userRepository.findById(officerId)
                .orElseThrow(() -> new IllegalArgumentException("Officer not found: " + officerId));
        if (officer.getRole() == com.intellicredit.domain.Role.APPLICANT) {
            throw new IllegalArgumentException("Cannot assign an applicant as a loan officer");
        }

        loan.setAssignedOfficer(officer);
        if (loan.getStatus() == LoanStatus.SUBMITTED) {
            loan.setStatus(LoanStatus.UNDER_REVIEW);
        }
        loan = loanRepository.save(loan);

        auditLogRepository.save(new AuditLog(
                loanId, actorEmail, "OFFICER_ASSIGNED",
                "Assigned to officer " + officer.getEmail()
        ));

        eventProducer.publishLoanEvent(new LoanEvent(
                loanId, "OFFICER_ASSIGNED", loan.getStatus(), actorEmail,
                "Assigned to " + officer.getFullName(), Instant.now()
        ));

        return toResponse(loan);
    }

    @Transactional
    @CacheEvict(value = "loans", key = "#loanId")
    public LoanResponse decideLoan(Long loanId, DecisionRequest request, String actorEmail) {
        LoanApplication loan = loanRepository.findByIdWithUsers(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        loan.setStatus(request.status());
        loan.setDecisionNotes(request.decisionNotes());
        loan = loanRepository.save(loan);
        if (meterRegistry != null && request.status() == LoanStatus.APPROVED) {
            meterRegistry.counter("intellicredit.loans.approved").increment();
        }

        auditLogRepository.save(new AuditLog(
                loanId, actorEmail, "STATUS_UPDATED_" + request.status().name(),
                request.decisionNotes() != null ? request.decisionNotes() : "Status updated"
        ));

        LoanEvent decisionEvent = new LoanEvent(
                loanId, "LOAN_DECISION", loan.getStatus(), actorEmail,
                "Your loan application #" + loanId + " is now " + loan.getStatus(), Instant.now()
        );
        eventProducer.publishLoanEvent(decisionEvent);
        eventProducer.publishNotification(decisionEvent);

        return toResponse(loan);
    }

    @Transactional
    @CacheEvict(value = "loans", key = "#loanId")
    public LoanResponse cancelLoan(Long loanId, String actorEmail) {
        LoanApplication loan = loanRepository.findByIdWithUsers(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        if (!loan.getApplicant().getEmail().equalsIgnoreCase(actorEmail)) {
            throw new AccessDeniedException("Only the applicant can cancel this loan application");
        }
        if (loan.getStatus() == LoanStatus.APPROVED || loan.getStatus() == LoanStatus.REJECTED || loan.getStatus() == LoanStatus.CANCELLED) {
            throw new IllegalArgumentException("Cannot cancel a loan that is already " + loan.getStatus());
        }

        loan.setStatus(LoanStatus.CANCELLED);
        loan.setDecisionNotes("Withdrawn by applicant");
        loan = loanRepository.save(loan);

        auditLogRepository.save(new AuditLog(
                loanId, actorEmail, "LOAN_CANCELLED",
                "Application withdrawn by applicant"
        ));

        eventProducer.publishLoanEvent(new LoanEvent(
                loanId, "LOAN_CANCELLED", loan.getStatus(), actorEmail,
                "Loan application #" + loanId + " withdrawn by applicant", Instant.now()
        ));

        return toResponse(loan);
    }

    @Transactional
    @CacheEvict(value = "loans", key = "#loanId")
    public LoanResponse submitApplicantDocuments(Long loanId, String documentNotes, String actorEmail) {
        if (documentNotes == null || documentNotes.isBlank()) {
            throw new IllegalArgumentException("Please provide document details or statement text.");
        }
        LoanApplication loan = loanRepository.findByIdWithUsers(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        if (!loan.getApplicant().getEmail().equalsIgnoreCase(actorEmail)) {
            throw new AccessDeniedException("Only the applicant can submit documents for this application");
        }
        if (loan.getStatus() == LoanStatus.APPROVED || loan.getStatus() == LoanStatus.REJECTED || loan.getStatus() == LoanStatus.CANCELLED) {
            throw new IllegalArgumentException("Cannot submit documents for a finalized loan (" + loan.getStatus() + ")");
        }

        String existing = loan.getDocumentText() != null ? loan.getDocumentText() : "";
        String combined = (existing.isBlank() ? "" : existing + "\n\n--- APPLICANT SUPPLEMENTAL DOCS ---\n") + documentNotes.trim();
        loan.setDocumentText(combined.length() > 5000 ? combined.substring(combined.length() - 5000) : combined);

        if (loan.getStatus() == LoanStatus.DOCUMENT_VERIFICATION) {
            loan.setStatus(LoanStatus.UNDER_REVIEW);
        }
        loan = loanRepository.save(loan);

        auditLogRepository.save(new AuditLog(
                loanId, actorEmail, "APPLICANT_DOCS_SUBMITTED",
                "Applicant submitted supplemental KYC/GST/Bank documents"
        ));

        eventProducer.publishLoanEvent(new LoanEvent(
                loanId, "APPLICANT_DOCS_SUBMITTED", loan.getStatus(), actorEmail,
                "Applicant uploaded requested documents for Loan #" + loanId, Instant.now()
        ));

        return toResponse(loan);
    }

    @Transactional
    @CacheEvict(value = "loans", key = "#loanId")
    public LoanResponse saveAiInsights(Long loanId, String extractedData, String summary, String actorEmail) {
        LoanApplication loan = loanRepository.findByIdWithUsers(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        loan.setAiExtractedData(extractedData);
        loan.setAiSummary(summary);
        loan = loanRepository.save(loan);

        auditLogRepository.save(new AuditLog(
                loanId, actorEmail, "AI_ANALYSIS_COMPLETED",
                "Generated AI document extraction and credit summary"
        ));
        return toResponse(loan);
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAuditLogs(Long loanId) {
        return auditLogRepository.findByLoanIdOrderByCreatedAtDesc(loanId).stream()
                .map(a -> new AuditLogResponse(a.getId(), a.getLoanId(), a.getActorEmail(), a.getAction(), a.getDetails(), a.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAuditLogsForActor(Long loanId, Authentication auth) {
        LoanResponse loan = getLoanById(loanId);
        enforceLoanAccess(loan, auth);
        return getAuditLogs(loanId);
    }

    private void enforceLoanAccess(LoanResponse loan, Authentication auth) {
        boolean isStaff = auth.getAuthorities().stream().anyMatch(a ->
                a.getAuthority().equals("ROLE_LOAN_OFFICER")
                || a.getAuthority().equals("ROLE_UNDERWRITER")
                || a.getAuthority().equals("ROLE_ADMIN"));
        if (!isStaff && !loan.applicantEmail().equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("You do not have permission to access this loan application");
        }
    }

    @Transactional(readOnly = true)
    public LoanPortfolioSummary getPortfolioSummary() {
        var all = loanRepository.findAll();
        long total = all.size();
        long approved = all.stream().filter(l -> l.getStatus() == LoanStatus.APPROVED).count();
        long underReview = all.stream().filter(l -> l.getStatus() == LoanStatus.UNDER_REVIEW || l.getStatus() == LoanStatus.SUBMITTED).count();
        double avgScore = all.stream().mapToInt(LoanApplication::getIntelliScore).average().orElse(0.0);
        java.math.BigDecimal approvedVolume = all.stream()
                .filter(l -> l.getStatus() == LoanStatus.APPROVED)
                .map(LoanApplication::getRequestedAmount)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        return new LoanPortfolioSummary(total, approved, underReview, Math.round(avgScore * 10.0) / 10.0, approvedVolume);
    }

    @Transactional(readOnly = true)
    public PortfolioAnalytics getPortfolioAnalytics() {
        var all = loanRepository.findAll();
        java.util.Map<String, Long> byRiskTier = new java.util.LinkedHashMap<>();
        for (String tier : List.of("AAA", "A", "BBB", "HIGH_RISK")) {
            byRiskTier.put(tier, all.stream().filter(l -> tier.equals(l.getRiskGrade())).count());
        }
        java.util.Map<String, Long> byStatus = new java.util.LinkedHashMap<>();
        for (LoanStatus st : LoanStatus.values()) {
            byStatus.put(st.name(), all.stream().filter(l -> l.getStatus() == st).count());
        }
        java.util.Map<String, Long> byFraud = new java.util.LinkedHashMap<>();
        for (String fv : List.of("CLEAR", "REVIEW_REQUIRED", "HIGH_FRAUD_RISK")) {
            byFraud.put(fv, all.stream().filter(l -> fv.equals(l.getFraudVerdict())).count());
        }
        return new PortfolioAnalytics(byRiskTier, byStatus, byFraud);
    }

    public LoanResponse toResponse(LoanApplication loan) {
        return new LoanResponse(
                loan.getId(),
                loan.getApplicant().getId(),
                loan.getApplicant().getFullName(),
                loan.getApplicant().getEmail(),
                loan.getAssignedOfficer() != null ? loan.getAssignedOfficer().getId() : null,
                loan.getAssignedOfficer() != null ? loan.getAssignedOfficer().getFullName() : null,
                loan.getRequestedAmount(),
                loan.getTermMonths(),
                loan.getLoanPurpose(),
                loan.getAnnualIncome(),
                loan.getCreditScore(),
                loan.getIntelliScore(),
                loan.getRiskGrade(),
                loan.getEstimatedDtiPercent(),
                loan.getRecommendedApr(),
                loan.getRecommendation(),
                loan.getFraudRiskScore(),
                loan.getFraudVerdict(),
                loan.getFraudFlags(),
                loan.getStatus(),
                loan.getAiExtractedData(),
                loan.getAiSummary(),
                loan.getDecisionNotes(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
