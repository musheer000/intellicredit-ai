package com.intellicredit.controller;

import com.intellicredit.domain.ConsentRecord;
import com.intellicredit.domain.GrievanceTicket;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.repository.ConsentRecordRepository;
import com.intellicredit.repository.GrievanceTicketRepository;
import com.intellicredit.service.CreditIntelligenceLabService;
import com.intellicredit.service.LoanLifecycleService;
import com.intellicredit.service.LoanService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class LoanLifecycleController {

    private final LoanService loanService;
    private final LoanLifecycleService lifecycleService;
    private final CreditIntelligenceLabService labService;
    private final ConsentRecordRepository consentRepository;
    private final GrievanceTicketRepository grievanceRepository;

    public LoanLifecycleController(
            LoanService loanService,
            LoanLifecycleService lifecycleService,
            CreditIntelligenceLabService labService,
            ConsentRecordRepository consentRepository,
            GrievanceTicketRepository grievanceRepository) {
        this.loanService = loanService;
        this.lifecycleService = lifecycleService;
        this.labService = labService;
        this.consentRepository = consentRepository;
        this.grievanceRepository = grievanceRepository;
    }

    @GetMapping("/loans/{id}/lifecycle")
    public Map<String, Object> getLifecycle(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.getLifecycleSnapshot(loan);
    }

    @PostMapping("/loans/{id}/accept-sanction")
    public Map<String, Object> acceptSanction(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        String eSignName = body.get("eSignName") != null ? String.valueOf(body.get("eSignName")) : "";
        boolean kfsAccepted = Boolean.TRUE.equals(body.get("kfsAccepted"));
        return lifecycleService.acceptSanction(loan, eSignName, kfsAccepted, auth.getName());
    }

    @PostMapping("/loans/{id}/disbursement/initiate")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> initiateDisbursement(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.initiateDisbursement(
                loan,
                String.valueOf(body.getOrDefault("bankAccount", "")),
                String.valueOf(body.getOrDefault("ifscCode", "")),
                Boolean.TRUE.equals(body.get("preDisbursalConditionsMet")),
                auth.getName()
        );
    }

    @PostMapping("/loans/{id}/disbursement/approve")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public Map<String, Object> approveDisbursement(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.approveDisbursement(loan, auth.getName());
    }

    @PostMapping("/loans/{id}/emandate")
    public Map<String, Object> registerEmandate(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.registerEmandate(loan, auth.getName());
    }

    @PostMapping("/loans/{id}/payments")
    public Map<String, Object> recordPayment(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        BigDecimal amt = new BigDecimal(String.valueOf(body.getOrDefault("amount", "0")));
        String type = String.valueOf(body.getOrDefault("paymentType", "EMI"));
        return lifecycleService.recordPayment(loan, amt, type, auth.getName());
    }

    @PostMapping("/loans/{id}/cooling-off-exit")
    public Map<String, Object> exitCoolingOff(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        int days = body != null && body.get("daysHeld") instanceof Number n ? n.intValue() : 1;
        return lifecycleService.exitCoolingOff(loan, days, auth.getName());
    }

    @PostMapping("/loans/{id}/kyc-aml")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> screenKycAml(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.runKycAmlScreening(
                loan,
                String.valueOf(body.getOrDefault("pan", "")),
                Boolean.TRUE.equals(body.get("videoKycCompleted")),
                Boolean.TRUE.equals(body.get("pepOrSanctionHit")),
                auth.getName()
        );
    }

    @PostMapping("/loans/{id}/committee/vote")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public Map<String, Object> committeeVote(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.recordCommitteeVote(loan, body.get("vote"), body.get("rationale"), auth.getName());
    }

    @PostMapping("/loans/{id}/document-forensics")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> documentForensics(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return lifecycleService.runDocumentForensics(
                loan,
                String.valueOf(body.getOrDefault("documentName", "Statement")),
                String.valueOf(body.getOrDefault("contentText", "")),
                Boolean.TRUE.equals(body.get("passwordProtected")),
                auth.getName()
        );
    }

    @PostMapping("/loans/{id}/co-applicants")
    public Map<String, Object> addCoApplicant(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        int score = body.get("creditScore") instanceof Number n ? n.intValue() : 720;
        return lifecycleService.addCoApplicant(
                loan,
                String.valueOf(body.getOrDefault("fullName", "")),
                String.valueOf(body.getOrDefault("relation", "CO_APPLICANT")),
                String.valueOf(body.getOrDefault("pan", "")),
                score,
                Boolean.TRUE.equals(body.get("consentGiven")),
                auth.getName()
        );
    }

    @PostMapping("/loans/{id}/collections")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> updateCollections(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        int dpd = body.get("daysPastDue") instanceof Number n ? n.intValue() : 0;
        return lifecycleService.updateCollections(loan, dpd, String.valueOf(body.getOrDefault("notes", "")), auth.getName());
    }

    // Phase 2: Consent Centre
    @GetMapping("/consents/my")
    public List<ConsentRecord> myConsents(Authentication auth) {
        return consentRepository.findByUserEmailOrderByGrantedAtDesc(auth.getName());
    }

    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.CREATED)
    public ConsentRecord grantConsent(@RequestBody Map<String, String> body, Authentication auth) {
        String scope = body.getOrDefault("dataScope", "BUREAU_CIBIL");
        String purpose = body.getOrDefault("purpose", "Credit underwriting & income verification");
        LocalDate expires = body.get("expiresOn") != null ? LocalDate.parse(body.get("expiresOn")) : LocalDate.now().plusMonths(6);
        return consentRepository.save(new ConsentRecord(auth.getName(), scope, purpose, expires));
    }

    @PatchMapping("/consents/{consentId}/withdraw")
    public ConsentRecord withdrawConsent(@PathVariable Long consentId, Authentication auth) {
        ConsentRecord rec = consentRepository.findById(consentId)
                .orElseThrow(() -> new IllegalArgumentException("Consent record not found"));
        if (!rec.getUserEmail().equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Cannot withdraw another user's consent.");
        }
        rec.setStatus("WITHDRAWN");
        rec.setWithdrawnAt(Instant.now());
        return consentRepository.save(rec);
    }

    // Phase 2: Grievance Desk
    @GetMapping("/grievances/my")
    public List<GrievanceTicket> myGrievances(Authentication auth) {
        return grievanceRepository.findByUserEmailOrderByCreatedAtDesc(auth.getName());
    }

    @GetMapping("/grievances")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public List<GrievanceTicket> allGrievances() {
        return grievanceRepository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/grievances")
    @ResponseStatus(HttpStatus.CREATED)
    public GrievanceTicket createGrievance(@RequestBody Map<String, Object> body, Authentication auth) {
        Long loanId = body.get("loanId") instanceof Number n ? n.longValue() : null;
        String subject = String.valueOf(body.getOrDefault("subject", "")).trim();
        String desc = String.valueOf(body.getOrDefault("description", "")).trim();
        if (subject.length() < 3 || desc.length() < 5) {
            throw new IllegalArgumentException("Grievance subject and description are required.");
        }
        return grievanceRepository.save(new GrievanceTicket(auth.getName(), loanId, subject, desc));
    }

    @PatchMapping("/grievances/{ticketId}/resolve")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public GrievanceTicket resolveGrievance(@PathVariable Long ticketId, @RequestBody Map<String, String> body) {
        GrievanceTicket t = grievanceRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Ticket not found"));
        t.setStatus(body.getOrDefault("status", "RESOLVED"));
        t.setResolutionNote(body.getOrDefault("resolutionNote", "Resolved by Nodal Grievance Desk."));
        if ("RESOLVED".equalsIgnoreCase(t.getStatus())) {
            t.setResolvedAt(Instant.now());
        }
        return grievanceRepository.save(t);
    }

    // Phase 3: Model Monitoring
    @GetMapping("/admin/model-monitoring")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public Map<String, Object> modelMonitoring() {
        return lifecycleService.getModelMonitoringSummary();
    }

    // 7-Feature Credit Intelligence Lab
    @PostMapping("/loans/time-machine")
    public Map<String, Object> loanTimeMachine(@RequestBody Map<String, Object> body) {
        double amount = body.get("amount") instanceof Number n ? n.doubleValue() : 35000;
        int term = body.get("termMonths") instanceof Number n ? n.intValue() : 36;
        double rate = body.get("annualRatePct") instanceof Number n ? n.doubleValue() : 9.5;
        double monthlyInc = body.get("monthlyIncome") instanceof Number n ? n.doubleValue() : 8500;
        double existingEmi = body.get("existingMonthlyEmi") instanceof Number n ? n.doubleValue() : 800;
        return labService.simulateLoanTimeMachine(
                amount, term, rate, monthlyInc, existingEmi,
                Boolean.TRUE.equals(body.get("salaryDrops20")),
                Boolean.TRUE.equals(body.get("rateRises2")),
                Boolean.TRUE.equals(body.get("seasonalDip"))
        );
    }

    @GetMapping("/loans/{id}/devils-advocate")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public Map<String, Object> devilsAdvocate(
            @PathVariable Long id,
            @RequestParam(defaultValue = "APPROVED") String stance,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return labService.buildDevilsAdvocate(loan, stance);
    }

    @GetMapping("/loans/{id}/evidence-memo")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public List<Map<String, Object>> evidenceMemo(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return labService.buildEvidenceLinkedMemo(loan);
    }

    @GetMapping("/loans/{id}/path-to-approval")
    public Map<String, Object> pathToApproval(@PathVariable Long id, Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        return labService.buildPathToApproval(loan);
    }

    @PostMapping("/loans/cashflow-heartbeat")
    public Map<String, Object> cashFlowHeartbeat(@RequestBody Map<String, Object> body) {
        double monthlyInc = body.get("monthlyIncome") instanceof Number n ? n.doubleValue() : 9500;
        double emi = body.get("emiAmount") instanceof Number n ? n.doubleValue() : 1200;
        int bounces = body.get("bouncedPayments") instanceof Number n ? n.intValue() : 1;
        return labService.buildCashFlowHeartbeat(monthlyInc, emi, bounces);
    }

    @PostMapping("/loans/{id}/money-trail")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    @SuppressWarnings("unchecked")
    public Map<String, Object> moneyTrail(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication auth) {
        loanService.getLoanByIdForActor(id, auth);
        List<Map<String, Object>> txns = body != null && body.get("transfers") instanceof List<?> l ? (List<Map<String, Object>>) l : null;
        return labService.analyzeMoneyTrail(txns);
    }

    @PostMapping("/loans/{id}/voice-guide")
    public Map<String, Object> voiceGuide(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            Authentication auth) {
        LoanResponse loan = loanService.getLoanByIdForActor(id, auth);
        String lang = body != null ? body.get("language") : "en";
        String q = body != null ? body.get("question") : "";
        return labService.voiceLoanGuide(loan, lang, q);
    }
}
