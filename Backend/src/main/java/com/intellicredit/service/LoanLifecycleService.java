package com.intellicredit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellicredit.domain.AuditLog;
import com.intellicredit.domain.LoanLifecycleRecord;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.domain.ModelDecisionLog;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.repository.AuditLogRepository;
import com.intellicredit.repository.LoanLifecycleRepository;
import com.intellicredit.repository.ModelDecisionLogRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Phase 1-3 Loan Lifecycle, Maker-Checker Disbursement, E-Mandate,
 * RBI Cooling-Off Exit, KYC/AML, Credit Committee Voting, Document Forensics,
 * Co-Applicants, Collections (SMA/NPA), and Model Monitoring Service.
 */
@Service
public class LoanLifecycleService {

    private final LoanLifecycleRepository lifecycleRepository;
    private final AuditLogRepository auditLogRepository;
    private final ModelDecisionLogRepository modelDecisionLogRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LoanLifecycleService(
            LoanLifecycleRepository lifecycleRepository,
            AuditLogRepository auditLogRepository,
            ModelDecisionLogRepository modelDecisionLogRepository) {
        this.lifecycleRepository = lifecycleRepository;
        this.auditLogRepository = auditLogRepository;
        this.modelDecisionLogRepository = modelDecisionLogRepository;
    }

    @Transactional
    public Map<String, Object> getLifecycleSnapshot(LoanResponse loan) {
        LoanLifecycleRecord rec = lifecycleRepository.findByLoanId(loan.id())
                .orElseGet(() -> {
                    LoanLifecycleRecord r = new LoanLifecycleRecord(loan.id());
                    if (loan.status() == LoanStatus.APPROVED) {
                        r.setSanctionStatus("OFFERED");
                        r.setSanctionExpiresAt(Instant.now().plus(14, ChronoUnit.DAYS));
                        r.setOutstandingPrincipal(loan.requestedAmount());
                    }
                    return lifecycleRepository.save(r);
                });

        if (loan.status() == LoanStatus.APPROVED && "NOT_ISSUED".equals(rec.getSanctionStatus())) {
            rec.setSanctionStatus("OFFERED");
            rec.setSanctionExpiresAt(Instant.now().plus(14, ChronoUnit.DAYS));
            if (rec.getOutstandingPrincipal().compareTo(BigDecimal.ZERO) == 0) {
                rec.setOutstandingPrincipal(loan.requestedAmount());
            }
            rec = lifecycleRepository.save(rec);
        }

        long hoursSinceUpdate = loan.updatedAt() != null
                ? ChronoUnit.HOURS.between(loan.updatedAt(), Instant.now())
                : 0L;
        boolean slaBreached = hoursSinceUpdate >= 48
                && (loan.status() == LoanStatus.SUBMITTED
                || loan.status() == LoanStatus.UNDER_REVIEW
                || loan.status() == LoanStatus.DOCUMENT_VERIFICATION);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("loanId", loan.id());
        out.put("sanctionStatus", rec.getSanctionStatus());
        out.put("sanctionExpiresAt", rec.getSanctionExpiresAt());
        out.put("applicantESignName", rec.getApplicantESignName());
        out.put("sanctionAcceptedAt", rec.getSanctionAcceptedAt());
        out.put("kfsAccepted", rec.isKfsAccepted());
        out.put("disbursementStatus", rec.getDisbursementStatus());
        out.put("maskedBankAccount", rec.getMaskedBankAccount());
        out.put("ifscCode", rec.getIfscCode());
        out.put("preDisbursalConditionsMet", rec.isPreDisbursalConditionsMet());
        out.put("disbursementMakerEmail", rec.getDisbursementMakerEmail());
        out.put("disbursementCheckerEmail", rec.getDisbursementCheckerEmail());
        out.put("disbursedAt", rec.getDisbursedAt());
        out.put("accountState", rec.getAccountState());
        out.put("outstandingPrincipal", rec.getOutstandingPrincipal());
        out.put("totalPaid", rec.getTotalPaid());
        out.put("emandateRegistered", rec.isEmandateRegistered());
        out.put("emandateRef", rec.getEmandateRef());
        out.put("paymentHistory", readList(rec.getPaymentHistoryJson()));
        out.put("kycAmlStatus", rec.getKycAmlStatus());
        out.put("videoKycCompleted", rec.isVideoKycCompleted());
        out.put("sanctionsScreening", rec.getSanctionsScreening());
        out.put("committeeVotes", readList(rec.getCommitteeVotesJson()));
        out.put("docForensics", readList(rec.getDocForensicsJson()));
        out.put("coApplicants", readList(rec.getCoApplicantsJson()));
        out.put("daysPastDue", rec.getDaysPastDue());
        out.put("collectionBucket", rec.getCollectionBucket());
        out.put("collectionNotes", rec.getCollectionNotes());
        out.put("hoursSinceUpdate", hoursSinceUpdate);
        out.put("slaBreached", slaBreached);
        return out;
    }

    @Transactional
    public Map<String, Object> acceptSanction(LoanResponse loan, String eSignName, boolean kfsAccepted, String actorEmail) {
        if (!loan.applicantEmail().equalsIgnoreCase(actorEmail)) {
            throw new AccessDeniedException("Only the applicant can accept and e-sign the sanction offer.");
        }
        if (loan.status() != LoanStatus.APPROVED) {
            throw new IllegalArgumentException("Sanction acceptance requires the loan to be APPROVED first.");
        }
        if (!kfsAccepted || eSignName == null || eSignName.trim().length() < 2) {
            throw new IllegalArgumentException("Please accept the RBI KFS and enter your full name for e-Sign.");
        }

        LoanLifecycleRecord rec = getOrCreate(loan);
        if (rec.getSanctionExpiresAt() != null && Instant.now().isAfter(rec.getSanctionExpiresAt())) {
            rec.setSanctionStatus("EXPIRED");
            lifecycleRepository.save(rec);
            throw new IllegalArgumentException("Sanction offer expired on " + rec.getSanctionExpiresAt());
        }

        rec.setSanctionStatus("ACCEPTED");
        rec.setApplicantESignName(eSignName.trim());
        rec.setKfsAccepted(true);
        rec.setSanctionAcceptedAt(Instant.now());
        rec.setOutstandingPrincipal(loan.requestedAmount());
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "SANCTION_ESIGNED",
                "Applicant accepted KFS & e-signed sanction as " + eSignName.trim()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> initiateDisbursement(LoanResponse loan, String bankAccount, String ifscCode, boolean conditionsMet, String makerEmail) {
        if (loan.status() != LoanStatus.APPROVED) {
            throw new IllegalArgumentException("Disbursement requires an APPROVED loan.");
        }
        LoanLifecycleRecord rec = getOrCreate(loan);
        if (!"ACCEPTED".equals(rec.getSanctionStatus())) {
            throw new IllegalArgumentException("Applicant must accept KFS & e-sign the sanction offer before disbursement.");
        }
        if (!conditionsMet) {
            throw new IllegalArgumentException("Pre-disbursal conditions must be marked complete.");
        }
        if (bankAccount == null || bankAccount.trim().length() < 6 || ifscCode == null || ifscCode.trim().length() < 4) {
            throw new IllegalArgumentException("Valid bank account number and IFSC code are required.");
        }
        String digits = bankAccount.trim();
        String masked = "XXXX" + digits.substring(Math.max(0, digits.length() - 4));

        rec.setMaskedBankAccount(masked);
        rec.setIfscCode(ifscCode.trim().toUpperCase());
        rec.setPreDisbursalConditionsMet(true);
        rec.setDisbursementMakerEmail(makerEmail);
        rec.setDisbursementStatus("MAKER_INITIATED");
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), makerEmail, "DISBURSEMENT_INITIATED",
                "Maker initiated payout to " + masked + " (" + rec.getIfscCode() + ")"));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> approveDisbursement(LoanResponse loan, String checkerEmail) {
        LoanLifecycleRecord rec = getOrCreate(loan);
        if (!"MAKER_INITIATED".equals(rec.getDisbursementStatus())) {
            throw new IllegalArgumentException("Disbursement has not been initiated by a Maker yet.");
        }
        if (rec.getDisbursementMakerEmail() != null && rec.getDisbursementMakerEmail().equalsIgnoreCase(checkerEmail)) {
            throw new AccessDeniedException("Maker-Checker violation: disbursement approver must be a different staff member than the initiator.");
        }

        rec.setDisbursementCheckerEmail(checkerEmail);
        rec.setDisbursementStatus("DISBURSED");
        rec.setDisbursedAt(Instant.now());
        rec.setAccountState("ACTIVE");
        rec.setOutstandingPrincipal(loan.requestedAmount());
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), checkerEmail, "DISBURSEMENT_APPROVED",
                "Checker approved direct disbursement of $" + loan.requestedAmount() + " to " + rec.getMaskedBankAccount()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> registerEmandate(LoanResponse loan, String actorEmail) {
        LoanLifecycleRecord rec = getOrCreate(loan);
        rec.setEmandateRegistered(true);
        rec.setEmandateRef("ENACH-" + loan.id() + "-" + (System.currentTimeMillis() % 100000));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "EMANDATE_REGISTERED",
                "Registered e-NACH auto-debit mandate " + rec.getEmandateRef()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> recordPayment(LoanResponse loan, BigDecimal amount, String paymentType, String actorEmail) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be positive.");
        }
        LoanLifecycleRecord rec = getOrCreate(loan);
        if (!"ACTIVE".equals(rec.getAccountState())) {
            throw new IllegalArgumentException("Payments are only accepted on ACTIVE disbursed loan accounts.");
        }

        String type = paymentType != null ? paymentType.trim().toUpperCase() : "EMI";
        BigDecimal outstanding = rec.getOutstandingPrincipal();
        BigDecimal applied = "FORECLOSURE".equals(type) ? outstanding : amount.min(outstanding);
        BigDecimal nextOutstanding = outstanding.subtract(applied).max(BigDecimal.ZERO);

        rec.setOutstandingPrincipal(nextOutstanding);
        rec.setTotalPaid(rec.getTotalPaid().add(applied));
        if (nextOutstanding.compareTo(BigDecimal.ZERO) == 0) {
            rec.setAccountState("CLOSED_FORECLOSED");
        }
        rec.setDaysPastDue(0);
        rec.setCollectionBucket("CURRENT");

        List<Map<String, Object>> history = readList(rec.getPaymentHistoryJson());
        history.add(Map.of(
                "type", type,
                "amount", applied,
                "remainingPrincipal", nextOutstanding,
                "paidBy", actorEmail,
                "paidAt", Instant.now().toString()
        ));
        rec.setPaymentHistoryJson(writeList(history));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "LOAN_PAYMENT_" + type,
                "Paid $" + applied + " (" + type + "); remaining principal $" + nextOutstanding));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> exitCoolingOff(LoanResponse loan, int daysHeld, String actorEmail) {
        if (!loan.applicantEmail().equalsIgnoreCase(actorEmail)) {
            throw new AccessDeniedException("Only the borrower can exercise RBI Cooling-Off exit.");
        }
        LoanLifecycleRecord rec = getOrCreate(loan);
        if (!"DISBURSED".equals(rec.getDisbursementStatus()) || !"ACTIVE".equals(rec.getAccountState())) {
            throw new IllegalArgumentException("Cooling-off exit applies only to active disbursed loans.");
        }
        int effectiveDays = Math.max(1, Math.min(daysHeld, 3));
        BigDecimal principal = rec.getOutstandingPrincipal();
        double apr = loan.recommendedApr() != null ? loan.recommendedApr().doubleValue() : 10.0;
        BigDecimal proportionateInterest = principal
                .multiply(BigDecimal.valueOf((apr / 100.0) * (effectiveDays / 365.0)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalPayoff = principal.add(proportionateInterest);

        rec.setTotalPaid(rec.getTotalPaid().add(totalPayoff));
        rec.setOutstandingPrincipal(BigDecimal.ZERO);
        rec.setAccountState("CLOSED_COOLING_OFF");
        List<Map<String, Object>> history = readList(rec.getPaymentHistoryJson());
        history.add(Map.of(
                "type", "COOLING_OFF_EXIT",
                "amount", totalPayoff,
                "proportionateInterest", proportionateInterest,
                "daysHeld", effectiveDays,
                "paidAt", Instant.now().toString()
        ));
        rec.setPaymentHistoryJson(writeList(history));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "RBI_COOLING_OFF_EXIT",
                "Borrower exited within " + effectiveDays + "-day cooling-off window (zero penalty); total payoff $" + totalPayoff));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> runKycAmlScreening(LoanResponse loan, String pan, boolean videoKycCompleted, boolean pepOrSanctionHit, String actorEmail) {
        LoanLifecycleRecord rec = getOrCreate(loan);
        boolean panOk = pan != null && pan.trim().toUpperCase().matches("^[A-Z]{5}[0-9]{4}[A-Z]$");
        rec.setVideoKycCompleted(videoKycCompleted);
        rec.setSanctionsScreening(pepOrSanctionHit ? "POTENTIAL_MATCH" : "CLEAR");
        rec.setKycAmlStatus((panOk && videoKycCompleted && !pepOrSanctionHit) ? "VERIFIED_CLEAR" : "AML_REVIEW");
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "KYC_AML_SCREENED",
                "KYC/AML=" + rec.getKycAmlStatus() + ", VideoKYC=" + videoKycCompleted + ", Sanctions=" + rec.getSanctionsScreening()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> recordCommitteeVote(LoanResponse loan, String vote, String rationale, String voterEmail) {
        String v = vote != null ? vote.trim().toUpperCase() : "APPROVE";
        if (!List.of("APPROVE", "REJECT", "DEFER").contains(v)) {
            throw new IllegalArgumentException("Vote must be APPROVE, REJECT, or DEFER.");
        }
        if (rationale == null || rationale.isBlank()) {
            throw new IllegalArgumentException("Committee vote requires a written rationale.");
        }
        LoanLifecycleRecord rec = getOrCreate(loan);
        List<Map<String, Object>> votes = readList(rec.getCommitteeVotesJson());
        votes.removeIf(item -> voterEmail.equalsIgnoreCase(String.valueOf(item.get("voterEmail"))));
        votes.add(Map.of(
                "voterEmail", voterEmail,
                "vote", v,
                "rationale", rationale.trim(),
                "votedAt", Instant.now().toString()
        ));
        rec.setCommitteeVotesJson(writeList(votes));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), voterEmail, "COMMITTEE_VOTE_" + v, rationale.trim()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> runDocumentForensics(LoanResponse loan, String documentName, String contentText, boolean passwordProtected, String actorEmail) {
        String text = contentText != null ? contentText : "";
        String hash = sha256Hex(text);
        LoanLifecycleRecord rec = getOrCreate(loan);
        List<Map<String, Object>> docs = readList(rec.getDocForensicsJson());
        boolean duplicate = docs.stream().anyMatch(d -> hash.equals(d.get("sha256")));
        boolean tamperSuspected = text.toLowerCase().contains("photoshop") || text.toLowerCase().contains("edited");

        docs.add(Map.of(
                "documentName", documentName != null && !documentName.isBlank() ? documentName.trim() : "Uploaded Statement",
                "sha256", hash.substring(0, 16),
                "duplicateDetected", duplicate,
                "tamperSuspected", tamperSuspected,
                "passwordProtectedSupported", passwordProtected,
                "ocrCharsExtracted", text.length(),
                "checkedAt", Instant.now().toString()
        ));
        rec.setDocForensicsJson(writeList(docs));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "DOCUMENT_FORENSICS_CHECK",
                "Checked " + documentName + " (duplicate=" + duplicate + ", tamper=" + tamperSuspected + ")"));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> addCoApplicant(LoanResponse loan, String fullName, String relation, String pan, int creditScore, boolean consentGiven, String actorEmail) {
        if (fullName == null || fullName.trim().length() < 2) {
            throw new IllegalArgumentException("Co-applicant / guarantor name is required.");
        }
        LoanLifecycleRecord rec = getOrCreate(loan);
        List<Map<String, Object>> list = readList(rec.getCoApplicantsJson());
        list.add(Map.of(
                "fullName", fullName.trim(),
                "relation", relation != null ? relation.trim().toUpperCase() : "CO_APPLICANT",
                "panMasked", pan != null && pan.length() >= 4 ? "XXXXX" + pan.substring(pan.length() - 4).toUpperCase() : "PENDING",
                "creditScore", Math.max(300, Math.min(900, creditScore)),
                "consentGiven", consentGiven,
                "kycStatus", consentGiven ? "VERIFIED" : "PENDING_CONSENT"
        ));
        rec.setCoApplicantsJson(writeList(list));
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "CO_APPLICANT_ADDED",
                "Added " + relation + ": " + fullName.trim() + " (score=" + creditScore + ")"));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public Map<String, Object> updateCollections(LoanResponse loan, int daysPastDue, String notes, String actorEmail) {
        int dpd = Math.max(0, daysPastDue);
        String bucket = dpd == 0 ? "CURRENT"
                : dpd <= 30 ? "SMA-0 (1-30d)"
                : dpd <= 60 ? "SMA-1 (31-60d)"
                : dpd <= 90 ? "SMA-2 (61-90d)"
                : "NPA (>90d)";

        LoanLifecycleRecord rec = getOrCreate(loan);
        rec.setDaysPastDue(dpd);
        rec.setCollectionBucket(bucket);
        rec.setCollectionNotes(notes != null ? notes.trim() : "");
        rec.setUpdatedAt(Instant.now());
        lifecycleRepository.save(rec);

        auditLogRepository.save(new AuditLog(loan.id(), actorEmail, "COLLECTIONS_UPDATED",
                "DPD=" + dpd + " (" + bucket + ") — " + rec.getCollectionNotes()));
        return getLifecycleSnapshot(loan);
    }

    @Transactional
    public void logModelDecision(Long loanId, String modelVersion, String mlSource, Integer creditScore, Double dtiPct, Double predictedPdPct, String decision, String actorEmail) {
        modelDecisionLogRepository.save(new ModelDecisionLog(
                loanId, modelVersion, mlSource, creditScore, dtiPct, predictedPdPct, decision, actorEmail
        ));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getModelMonitoringSummary() {
        List<ModelDecisionLog> logs = modelDecisionLogRepository.findTop50ByOrderByLoggedAtDesc();
        long total = logs.size();
        long approveCount = logs.stream().filter(l -> "APPROVE".equalsIgnoreCase(l.getRecommendedDecision()) || "APPROVED".equalsIgnoreCase(l.getRecommendedDecision())).count();
        double avgPd = logs.stream().filter(l -> l.getPredictedPdPct() != null).mapToDouble(ModelDecisionLog::getPredictedPdPct).average().orElse(0.0);
        double avgDti = logs.stream().filter(l -> l.getDtiPct() != null).mapToDouble(ModelDecisionLog::getDtiPct).average().orElse(0.0);
        String driftStatus = avgPd > 18.0 ? "DRIFT_ALERT_HIGH_PD" : "STABLE_WITHIN_BAND";

        return Map.of(
                "totalDecisionsLogged", total,
                "approvalRatePct", total > 0 ? Math.round((approveCount * 1000.0) / total) / 10.0 : 0.0,
                "averagePredictedPdPct", Math.round(avgPd * 100.0) / 100.0,
                "averageDtiPct", Math.round(avgDti * 100.0) / 100.0,
                "driftStatus", driftStatus,
                "recentLogs", logs
        );
    }

    private LoanLifecycleRecord getOrCreate(LoanResponse loan) {
        return lifecycleRepository.findByLoanId(loan.id()).orElseGet(() -> {
            LoanLifecycleRecord r = new LoanLifecycleRecord(loan.id());
            if (loan.status() == LoanStatus.APPROVED) {
                r.setSanctionStatus("OFFERED");
                r.setSanctionExpiresAt(Instant.now().plus(14, ChronoUnit.DAYS));
                r.setOutstandingPrincipal(loan.requestedAmount());
            }
            return lifecycleRepository.save(r);
        });
    }

    private List<Map<String, Object>> readList(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return new ArrayList<>();
        }
    }

    private String writeList(List<Map<String, Object>> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception ex) {
            return String.valueOf(input.hashCode());
        }
    }
}
