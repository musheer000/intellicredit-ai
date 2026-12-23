package com.intellicredit.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "loan_lifecycle_records", indexes = {
        @Index(name = "idx_lifecycle_loan", columnList = "loanId", unique = true)
})
public class LoanLifecycleRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long loanId;

    // Phase 1: Sanction & Acceptance
    @Column(length = 40)
    private String sanctionStatus = "NOT_ISSUED"; // NOT_ISSUED, OFFERED, ACCEPTED, EXPIRED
    private Instant sanctionExpiresAt;
    @Column(length = 120)
    private String applicantESignName;
    private Instant sanctionAcceptedAt;
    private boolean kfsAccepted = false;

    // Phase 1: Maker-Checker Disbursement
    @Column(length = 40)
    private String disbursementStatus = "PENDING"; // PENDING, MAKER_INITIATED, DISBURSED
    @Column(length = 40)
    private String maskedBankAccount;
    @Column(length = 20)
    private String ifscCode;
    private boolean preDisbursalConditionsMet = false;
    @Column(length = 180)
    private String disbursementMakerEmail;
    @Column(length = 180)
    private String disbursementCheckerEmail;
    private Instant disbursedAt;

    // Phase 1: Loan Account, E-Mandate, Payments & Cooling-Off
    @Column(length = 40)
    private String accountState = "PRE_DISBURSAL"; // PRE_DISBURSAL, ACTIVE, CLOSED_FORECLOSED, CLOSED_COOLING_OFF
    @Column(precision = 15, scale = 2)
    private BigDecimal outstandingPrincipal = BigDecimal.ZERO;
    @Column(precision = 15, scale = 2)
    private BigDecimal totalPaid = BigDecimal.ZERO;
    private boolean emandateRegistered = false;
    @Column(length = 64)
    private String emandateRef;
    @Column(columnDefinition = "TEXT")
    private String paymentHistoryJson = "[]";

    // Phase 2: KYC/AML & Credit Committee
    @Column(length = 40)
    private String kycAmlStatus = "PENDING"; // PENDING, VERIFIED_CLEAR, AML_REVIEW
    private boolean videoKycCompleted = false;
    @Column(length = 40)
    private String sanctionsScreening = "NOT_RUN";
    @Column(columnDefinition = "TEXT")
    private String committeeVotesJson = "[]";

    // Phase 3: Document Forensics, Co-Applicants & Collections
    @Column(columnDefinition = "TEXT")
    private String docForensicsJson = "[]";
    @Column(columnDefinition = "TEXT")
    private String coApplicantsJson = "[]";
    private int daysPastDue = 0;
    @Column(length = 40)
    private String collectionBucket = "CURRENT";
    @Column(length = 400)
    private String collectionNotes;

    private Instant updatedAt = Instant.now();

    public LoanLifecycleRecord() {}

    public LoanLifecycleRecord(Long loanId) {
        this.loanId = loanId;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public void setLoanId(Long loanId) { this.loanId = loanId; }
    public String getSanctionStatus() { return sanctionStatus; }
    public void setSanctionStatus(String sanctionStatus) { this.sanctionStatus = sanctionStatus; }
    public Instant getSanctionExpiresAt() { return sanctionExpiresAt; }
    public void setSanctionExpiresAt(Instant sanctionExpiresAt) { this.sanctionExpiresAt = sanctionExpiresAt; }
    public String getApplicantESignName() { return applicantESignName; }
    public void setApplicantESignName(String applicantESignName) { this.applicantESignName = applicantESignName; }
    public Instant getSanctionAcceptedAt() { return sanctionAcceptedAt; }
    public void setSanctionAcceptedAt(Instant sanctionAcceptedAt) { this.sanctionAcceptedAt = sanctionAcceptedAt; }
    public boolean isKfsAccepted() { return kfsAccepted; }
    public void setKfsAccepted(boolean kfsAccepted) { this.kfsAccepted = kfsAccepted; }
    public String getDisbursementStatus() { return disbursementStatus; }
    public void setDisbursementStatus(String disbursementStatus) { this.disbursementStatus = disbursementStatus; }
    public String getMaskedBankAccount() { return maskedBankAccount; }
    public void setMaskedBankAccount(String maskedBankAccount) { this.maskedBankAccount = maskedBankAccount; }
    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
    public boolean isPreDisbursalConditionsMet() { return preDisbursalConditionsMet; }
    public void setPreDisbursalConditionsMet(boolean preDisbursalConditionsMet) { this.preDisbursalConditionsMet = preDisbursalConditionsMet; }
    public String getDisbursementMakerEmail() { return disbursementMakerEmail; }
    public void setDisbursementMakerEmail(String disbursementMakerEmail) { this.disbursementMakerEmail = disbursementMakerEmail; }
    public String getDisbursementCheckerEmail() { return disbursementCheckerEmail; }
    public void setDisbursementCheckerEmail(String disbursementCheckerEmail) { this.disbursementCheckerEmail = disbursementCheckerEmail; }
    public Instant getDisbursedAt() { return disbursedAt; }
    public void setDisbursedAt(Instant disbursedAt) { this.disbursedAt = disbursedAt; }
    public String getAccountState() { return accountState; }
    public void setAccountState(String accountState) { this.accountState = accountState; }
    public BigDecimal getOutstandingPrincipal() { return outstandingPrincipal; }
    public void setOutstandingPrincipal(BigDecimal outstandingPrincipal) { this.outstandingPrincipal = outstandingPrincipal; }
    public BigDecimal getTotalPaid() { return totalPaid; }
    public void setTotalPaid(BigDecimal totalPaid) { this.totalPaid = totalPaid; }
    public boolean isEmandateRegistered() { return emandateRegistered; }
    public void setEmandateRegistered(boolean emandateRegistered) { this.emandateRegistered = emandateRegistered; }
    public String getEmandateRef() { return emandateRef; }
    public void setEmandateRef(String emandateRef) { this.emandateRef = emandateRef; }
    public String getPaymentHistoryJson() { return paymentHistoryJson; }
    public void setPaymentHistoryJson(String paymentHistoryJson) { this.paymentHistoryJson = paymentHistoryJson; }
    public String getKycAmlStatus() { return kycAmlStatus; }
    public void setKycAmlStatus(String kycAmlStatus) { this.kycAmlStatus = kycAmlStatus; }
    public boolean isVideoKycCompleted() { return videoKycCompleted; }
    public void setVideoKycCompleted(boolean videoKycCompleted) { this.videoKycCompleted = videoKycCompleted; }
    public String getSanctionsScreening() { return sanctionsScreening; }
    public void setSanctionsScreening(String sanctionsScreening) { this.sanctionsScreening = sanctionsScreening; }
    public String getCommitteeVotesJson() { return committeeVotesJson; }
    public void setCommitteeVotesJson(String committeeVotesJson) { this.committeeVotesJson = committeeVotesJson; }
    public String getDocForensicsJson() { return docForensicsJson; }
    public void setDocForensicsJson(String docForensicsJson) { this.docForensicsJson = docForensicsJson; }
    public String getCoApplicantsJson() { return coApplicantsJson; }
    public void setCoApplicantsJson(String coApplicantsJson) { this.coApplicantsJson = coApplicantsJson; }
    public int getDaysPastDue() { return daysPastDue; }
    public void setDaysPastDue(int daysPastDue) { this.daysPastDue = daysPastDue; }
    public String getCollectionBucket() { return collectionBucket; }
    public void setCollectionBucket(String collectionBucket) { this.collectionBucket = collectionBucket; }
    public String getCollectionNotes() { return collectionNotes; }
    public void setCollectionNotes(String collectionNotes) { this.collectionNotes = collectionNotes; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
