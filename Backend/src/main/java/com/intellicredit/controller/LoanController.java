package com.intellicredit.controller;

import com.intellicredit.client.ResilientMlGateway;
import com.intellicredit.client.ResilientRiskGateway;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.*;
import com.intellicredit.security.SsrfGuard;
import com.intellicredit.service.AmortizationEngine;
import com.intellicredit.service.AutoUnderwritingService;
import com.intellicredit.service.CounterOfferEngine;
import com.intellicredit.service.CreditAppraisalEngine;
import com.intellicredit.service.ExpectedLossEngine;
import com.intellicredit.service.IdempotencyService;
import com.intellicredit.service.IndianBankingComplianceService;
import com.intellicredit.service.LoanLifecycleService;
import com.intellicredit.service.LoanService;
import com.intellicredit.service.StructuredCreditEvaluationService;
import com.intellicredit.service.UnderwriterDecisionEngine;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/loans", "/api/v1/loans"})
public class LoanController {

    private final LoanService loanService;
    private final IdempotencyService idempotencyService;
    private final AmortizationEngine amortizationEngine;
    private final ExpectedLossEngine expectedLossEngine;
    private final AutoUnderwritingService autoUnderwritingService;
    private final ResilientRiskGateway resilientRiskGateway;
    private final ResilientMlGateway resilientMlGateway;
    private final IndianBankingComplianceService indianComplianceService;
    private final CounterOfferEngine counterOfferEngine;
    private final CreditAppraisalEngine creditAppraisalEngine;
    private final UnderwriterDecisionEngine underwriterDecisionEngine;
    private final StructuredCreditEvaluationService structuredEvaluationService;
    private final LoanLifecycleService lifecycleService;
    private final SsrfGuard ssrfGuard;

    public LoanController(
            LoanService loanService,
            IdempotencyService idempotencyService,
            AmortizationEngine amortizationEngine,
            ExpectedLossEngine expectedLossEngine,
            AutoUnderwritingService autoUnderwritingService,
            ResilientRiskGateway resilientRiskGateway,
            ResilientMlGateway resilientMlGateway,
            IndianBankingComplianceService indianComplianceService,
            CounterOfferEngine counterOfferEngine,
            CreditAppraisalEngine creditAppraisalEngine,
            UnderwriterDecisionEngine underwriterDecisionEngine,
            StructuredCreditEvaluationService structuredEvaluationService,
            LoanLifecycleService lifecycleService,
            SsrfGuard ssrfGuard) {
        this.loanService = loanService;
        this.idempotencyService = idempotencyService;
        this.amortizationEngine = amortizationEngine;
        this.expectedLossEngine = expectedLossEngine;
        this.autoUnderwritingService = autoUnderwritingService;
        this.resilientRiskGateway = resilientRiskGateway;
        this.resilientMlGateway = resilientMlGateway;
        this.indianComplianceService = indianComplianceService;
        this.counterOfferEngine = counterOfferEngine;
        this.creditAppraisalEngine = creditAppraisalEngine;
        this.underwriterDecisionEngine = underwriterDecisionEngine;
        this.structuredEvaluationService = structuredEvaluationService;
        this.lifecycleService = lifecycleService;
        this.ssrfGuard = ssrfGuard;
    }

    @PostMapping("/simulate")
    public AmortizationEngine.SimulationResult simulateLoan(@Valid @RequestBody CreateLoanRequest request) {
        return amortizationEngine.simulate(
                request.requestedAmount(),
                request.termMonths(),
                request.loanPurpose(),
                request.annualIncome(),
                request.creditScore()
        );
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LoanResponse createLoan(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateLoanRequest request,
            Authentication auth) {
        return idempotencyService.getCachedResponse(idempotencyKey, auth.getName())
                .orElseGet(() -> {
                    LoanResponse created = loanService.createLoan(request, auth.getName());
                    idempotencyService.saveResponse(idempotencyKey, auth.getName(), created);
                    return created;
                });
    }

    @GetMapping("/{id}")
    public LoanResponse getLoan(@PathVariable Long id, Authentication auth) {
        return loanService.getLoanByIdForActor(id, auth);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Page<LoanResponse> listLoans(
            @RequestParam(required = false) LoanStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return loanService.listLoans(status, pageable);
    }

    @GetMapping("/my")
    public Page<LoanResponse> listMyLoans(
            Authentication auth,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return loanService.listMyLoans(auth.getName(), pageable);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public LoanPortfolioSummary getSummary() {
        return loanService.getPortfolioSummary();
    }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public PortfolioAnalytics getAnalytics() {
        return loanService.getPortfolioAnalytics();
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'ADMIN')")
    public LoanResponse assignOfficer(
            @PathVariable Long id,
            @Valid @RequestBody AssignOfficerRequest request,
            Authentication auth) {
        return loanService.assignOfficer(id, request.officerId(), auth.getName());
    }

    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public LoanResponse decideLoan(
            @PathVariable Long id,
            @Valid @RequestBody DecisionRequest request,
            Authentication auth) {
        boolean isOfficerOnly = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_LOAN_OFFICER".equals(a.getAuthority()))
                && auth.getAuthorities().stream().noneMatch(a -> "ROLE_UNDERWRITER".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
        if (isOfficerOnly && (request.status() == LoanStatus.APPROVED || request.status() == LoanStatus.REJECTED)) {
            throw new org.springframework.security.access.AccessDeniedException("Final sanction or decline requires an Underwriter or Admin.");
        }
        if (request.status() == LoanStatus.REJECTED && (request.decisionNotes() == null || request.decisionNotes().trim().length() < 5)) {
            throw new IllegalArgumentException("Declining a loan requires a mandatory reason code / explanation note (min 5 chars).");
        }
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (request.status() == LoanStatus.APPROVED && !isAdmin) {
            LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
            if (loan.requestedAmount().doubleValue() > 250_000.0) {
                Map<String, Object> lc = lifecycleService.getLifecycleSnapshot(loan);
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> votes = (List<Map<String, Object>>) lc.getOrDefault("committeeVotes", List.of());
                long approvals = votes.stream().filter(v -> "APPROVE".equals(v.get("vote"))).count();
                if (approvals < 2) {
                    throw new IllegalArgumentException("Loans above $250,000 exceed individual Underwriter limit and require >= 2 Credit Committee APPROVE votes or Admin sign-off.");
                }
            }
        }
        return loanService.decideLoan(id, request, auth.getName());
    }

    @PostMapping("/{id}/auto-decision")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public LoanResponse autoDecideLoan(@PathVariable Long id, Authentication auth) {
        return autoUnderwritingService.evaluateAndDecide(id, auth.getName());
    }

    @GetMapping("/sample-memo")
    public CreditAppraisalEngine.AppraisalReport getSampleCreditMemo() {
        return creditAppraisalEngine.buildSamplePublicMemo();
    }

    @PostMapping("/{id}/appraisal")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public CreditAppraisalEngine.AppraisalReport runCreditAppraisal(
            @PathVariable Long id,
            @RequestBody CreditAppraisalEngine.AppraisalRequest request,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return creditAppraisalEngine.evaluate(loan, request);
    }

    @GetMapping("/{id}/appraisal")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> getDefaultAppraisal(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        Map<String, Object> defaults = creditAppraisalEngine.defaultRequestFromLoan(loan);
        CreditAppraisalEngine.AppraisalRequest req = new CreditAppraisalEngine.AppraisalRequest(
                ((Number) defaults.get("ebitdaUsd")).doubleValue(),
                ((Number) defaults.get("annualDebtServiceUsd")).doubleValue(),
                ((Number) defaults.get("annualInterestExpenseUsd")).doubleValue(),
                ((Number) defaults.get("totalOutsideLiabilitiesUsd")).doubleValue(),
                ((Number) defaults.get("tangibleNetWorthUsd")).doubleValue(),
                ((Number) defaults.get("gstTurnoverUsd")).doubleValue(),
                ((Number) defaults.get("bankCreditsUsd")).doubleValue(),
                ((Number) defaults.get("itrIncomeUsd")).doubleValue(),
                "MACHINERY",
                loan.requestedAmount().doubleValue() * 1.4,
                true,
                true,
                0,
                "",
                "Maintain DSCR >= 1.25x & submit quarterly GST-3B"
        );
        return Map.of("defaults", defaults, "report", creditAppraisalEngine.evaluate(loan, req));
    }

    @GetMapping("/{id}/underwriter-workbench")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public UnderwriterDecisionEngine.WorkbenchReport getDefaultUnderwriterWorkbench(
            @PathVariable Long id,
            @RequestParam(defaultValue = "DEEP_DIVE") String mode,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        UnderwriterDecisionEngine.WorkbenchReport report = underwriterDecisionEngine.evaluate(loan, underwriterDecisionEngine.defaultRequest(loan, mode));
        lifecycleService.logModelDecision(loan.id(), "ic-uw-v1", report.mlSource(), loan.creditScore(),
                loan.estimatedDtiPercent().doubleValue(), report.mlBasePdPct(), report.recommendedAction(), auth.getName());
        return report;
    }

    @PostMapping("/{id}/underwriter-workbench")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public UnderwriterDecisionEngine.WorkbenchReport runUnderwriterWorkbench(
            @PathVariable Long id,
            @RequestBody UnderwriterDecisionEngine.WorkbenchRequest request,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        UnderwriterDecisionEngine.WorkbenchReport report = underwriterDecisionEngine.evaluate(loan, request);
        lifecycleService.logModelDecision(loan.id(), "ic-uw-v1", report.mlSource(), loan.creditScore(),
                loan.estimatedDtiPercent().doubleValue(), report.mlBasePdPct(), report.recommendedAction(), auth.getName());
        return report;
    }

    @PatchMapping("/{id}/cancel")
    public LoanResponse cancelLoan(@PathVariable Long id, Authentication auth) {
        return loanService.cancelLoan(id, auth.getName());
    }

    @PostMapping("/{id}/submit-documents")
    public LoanResponse submitApplicantDocuments(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        return loanService.submitApplicantDocuments(id, body.get("documentNotes"), auth.getName());
    }

    @GetMapping("/{id}/audit")
    public List<AuditLogResponse> getAuditLogs(@PathVariable Long id, Authentication auth) {
        return loanService.getAuditLogsForActor(id, auth);
    }

    @GetMapping("/{id}/risk-simulation")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public ExpectedLossEngine.RiskSimulationResult getRiskSimulation(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return expectedLossEngine.simulate(loan);
    }

    @GetMapping("/{id}/cross-service-events")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> getCrossServiceRiskEvents(@PathVariable Long id) {
        return resilientRiskGateway.fetchLoanRiskEvents(id);
    }

    @GetMapping("/{id}/ml-intelligence")
    public Map<String, Object> getLoanMlIntelligence(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return resilientMlGateway.predictCreditIntelligence(Map.of(
                "amount", loan.requestedAmount(),
                "tenureMonths", loan.termMonths(),
                "annualIncome", loan.annualIncome(),
                "creditScore", loan.creditScore(),
                "debtToIncomeRatio", loan.estimatedDtiPercent() != null ? loan.estimatedDtiPercent() : 25.0,
                "loanType", inferLoanType(loan.loanPurpose())
        ));
    }

    @PostMapping("/ml-preview")
    public Map<String, Object> previewMlIntelligence(@Valid @RequestBody CreateLoanRequest request) {
        double monthlyIncome = request.annualIncome().doubleValue() / 12.0;
        double approxMonthlyInstallment = request.requestedAmount().doubleValue() / Math.max(request.termMonths(), 1);
        double dti = Math.min(Math.max((approxMonthlyInstallment / Math.max(monthlyIncome, 1.0)) * 100.0, 5.0), 95.0);
        return resilientMlGateway.predictCreditIntelligence(Map.of(
                "amount", request.requestedAmount(),
                "tenureMonths", request.termMonths(),
                "annualIncome", request.annualIncome(),
                "creditScore", request.creditScore(),
                "debtToIncomeRatio", Math.round(dti * 100.0) / 100.0,
                "loanType", inferLoanType(request.loanPurpose())
        ));
    }

    private String inferLoanType(String purpose) {
        if (purpose == null) return "PERSONAL";
        String p = purpose.toUpperCase();
        if (p.contains("HOME") || p.contains("MORTGAGE") || p.contains("HOUSE")) return "HOME";
        if (p.contains("AUTO") || p.contains("CAR") || p.contains("VEHICLE")) return "AUTO";
        if (p.contains("EDU") || p.contains("TUITION") || p.contains("STUDENT")) return "EDUCATION";
        if (p.contains("BUS") || p.contains("ENTERPRISE") || p.contains("WORKING")) return "BUSINESS";
        return "PERSONAL";
    }

    @PostMapping("/validate-source-url")
    public Map<String, Object> validateExternalSourceUrl(@RequestBody Map<String, String> body) {
        String url = body.get("url");
        ssrfGuard.validateExternalUrl(url);
        return Map.of("valid", true, "url", url);
    }

    @GetMapping("/{id}/rbi-kfs")
    public IndianBankingComplianceService.RbiKfsReport getRbiKfs(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return indianComplianceService.buildKfsReport(loan);
    }

    @GetMapping("/{id}/counter-offer")
    public CounterOfferEngine.CounterOfferPlan getCounterOffer(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return counterOfferEngine.generatePlan(loan);
    }

    @PostMapping("/counter-offer-preview")
    public CounterOfferEngine.CounterOfferPlan previewCounterOffer(@Valid @RequestBody CreateLoanRequest request) {
        var sim = amortizationEngine.simulate(
                request.requestedAmount(),
                request.termMonths(),
                request.loanPurpose(),
                request.annualIncome(),
                request.creditScore()
        );
        return counterOfferEngine.generatePlan(
                0L,
                request.requestedAmount(),
                request.termMonths(),
                request.annualIncome(),
                sim.offeredApr().doubleValue(),
                sim.stressedDtiPercent().doubleValue()
        );
    }

    @PostMapping("/indian-compliance-check")
    public Map<String, Object> checkIndianCompliance(@RequestBody Map<String, Object> body) {
        java.math.BigDecimal amount = new java.math.BigDecimal(String.valueOf(body.getOrDefault("requestedAmount", "25000")));
        int termMonths = Integer.parseInt(String.valueOf(body.getOrDefault("termMonths", "36")));
        String purpose = String.valueOf(body.getOrDefault("loanPurpose", "SME Equipment"));
        int creditScore = Integer.parseInt(String.valueOf(body.getOrDefault("creditScore", "750")));
        double foir = Double.parseDouble(String.valueOf(body.getOrDefault("foirPercent", "22.0")));
        double apr = Double.parseDouble(String.valueOf(body.getOrDefault("aprPercent", "9.5")));
        String pan = body.get("pan") != null ? String.valueOf(body.get("pan")) : "";
        String aadhaar = body.get("aadhaar") != null ? String.valueOf(body.get("aadhaar")) : "";
        return indianComplianceService.buildRbiPreview(amount, termMonths, purpose, creditScore, foir, apr, pan, aadhaar);
    }

    @PostMapping("/prepayment-compare")
    public Map<String, Object> comparePrepayment(@RequestBody Map<String, Object> body) {
        double principal = Double.parseDouble(String.valueOf(body.getOrDefault("requestedAmount", "35000")));
        int termMonths = Math.max(6, Integer.parseInt(String.valueOf(body.getOrDefault("termMonths", "36"))));
        double apr = Double.parseDouble(String.valueOf(body.getOrDefault("aprPercent", "8.5")));
        double extraMonthly = Math.max(0.0, Double.parseDouble(String.valueOf(body.getOrDefault("extraMonthlyPayment", "250"))));

        double r = (apr / 100.0) / 12.0;
        double factor = Math.pow(1.0 + r, termMonths);
        double baseEmi = (principal * r * factor) / Math.max(1e-9, factor - 1.0);
        double baseInterest = Math.max(0.0, baseEmi * termMonths - principal);

        double bal = principal;
        double accelInterest = 0.0;
        int accelMonths = 0;
        while (bal > 0.01 && accelMonths < termMonths * 2) {
            double interest = bal * r;
            double payment = Math.min(bal + interest, baseEmi + extraMonthly);
            accelInterest += interest;
            bal = bal + interest - payment;
            accelMonths++;
        }

        int extTerm = Math.min(360, termMonths + 12);
        double extFactor = Math.pow(1.0 + r, extTerm);
        double extEmi = (principal * r * extFactor) / Math.max(1e-9, extFactor - 1.0);
        double extInterest = Math.max(0.0, extEmi * extTerm - principal);

        return Map.of(
                "baseEmiUsd", Math.round(baseEmi * 100.0) / 100.0,
                "baseTotalInterestUsd", Math.round(baseInterest * 100.0) / 100.0,
                "acceleratedMonths", accelMonths,
                "monthsSaved", Math.max(0, termMonths - accelMonths),
                "acceleratedTotalInterestUsd", Math.round(accelInterest * 100.0) / 100.0,
                "interestSavedUsd", Math.round(Math.max(0.0, baseInterest - accelInterest) * 100.0) / 100.0,
                "extendedTermMonths", extTerm,
                "extendedEmiUsd", Math.round(extEmi * 100.0) / 100.0,
                "extendedTotalInterestUsd", Math.round(extInterest * 100.0) / 100.0
        );
    }

    @PostMapping("/evaluate-structured")
    public StructuredCreditEvaluationService.EvaluationResult evaluateStructured(@RequestBody Map<String, Object> body) {
        return structuredEvaluationService.evaluate(body, java.time.LocalDate.now());
    }
}
