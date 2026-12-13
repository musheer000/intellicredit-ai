package com.intellicredit.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
    name = "loan_applications",
    indexes = {
        @Index(name = "idx_loan_status", columnList = "status"),
        @Index(name = "idx_loan_applicant", columnList = "applicant_id"),
        @Index(name = "idx_loan_officer", columnList = "assigned_officer_id"),
        @Index(name = "idx_loan_created_at", columnList = "created_at")
    }
)
public class LoanApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "applicant_id", nullable = false)
    private User applicant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_officer_id")
    private User assignedOfficer;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal requestedAmount;

    @Column(nullable = false)
    private Integer termMonths;

    @Column(nullable = false, length = 120)
    private String loanPurpose;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal annualIncome;

    @Column(nullable = false)
    private Integer creditScore;

    @Column(nullable = false)
    private Integer intelliScore = 0;

    @Column(nullable = false, length = 20)
    private String riskGrade = "PENDING";

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal estimatedDtiPercent = BigDecimal.ZERO;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal recommendedApr = BigDecimal.ZERO;

    @Column(nullable = false, length = 32)
    private String recommendation = "PENDING";

    @Column(nullable = false)
    private Integer fraudRiskScore = 0;

    @Column(nullable = false, length = 32)
    private String fraudVerdict = "CLEAR";

    @Column(length = 500)
    private String fraudFlags = "NONE";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private LoanStatus status = LoanStatus.SUBMITTED;

    @Column(columnDefinition = "TEXT")
    private String documentText;

    @Column(columnDefinition = "TEXT")
    private String aiExtractedData;

    @Column(columnDefinition = "TEXT")
    private String aiSummary;

    @Column(length = 500)
    private String decisionNotes;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected LoanApplication() {
    }

    public LoanApplication(
            User applicant,
            BigDecimal requestedAmount,
            Integer termMonths,
            String loanPurpose,
            BigDecimal annualIncome,
            Integer creditScore,
            String documentText) {
        this.applicant = applicant;
        this.requestedAmount = requestedAmount;
        this.termMonths = termMonths;
        this.loanPurpose = loanPurpose;
        this.annualIncome = annualIncome;
        this.creditScore = creditScore;
        this.documentText = documentText;
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getApplicant() {
        return applicant;
    }

    public User getAssignedOfficer() {
        return assignedOfficer;
    }

    public void setAssignedOfficer(User assignedOfficer) {
        this.assignedOfficer = assignedOfficer;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public Integer getTermMonths() {
        return termMonths;
    }

    public String getLoanPurpose() {
        return loanPurpose;
    }

    public BigDecimal getAnnualIncome() {
        return annualIncome;
    }

    public Integer getCreditScore() {
        return creditScore;
    }

    public Integer getIntelliScore() {
        return intelliScore;
    }

    public void setIntelliScore(Integer intelliScore) {
        this.intelliScore = intelliScore;
    }

    public String getRiskGrade() {
        return riskGrade;
    }

    public void setRiskGrade(String riskGrade) {
        this.riskGrade = riskGrade;
    }

    public BigDecimal getEstimatedDtiPercent() {
        return estimatedDtiPercent;
    }

    public void setEstimatedDtiPercent(BigDecimal estimatedDtiPercent) {
        this.estimatedDtiPercent = estimatedDtiPercent;
    }

    public BigDecimal getRecommendedApr() {
        return recommendedApr;
    }

    public void setRecommendedApr(BigDecimal recommendedApr) {
        this.recommendedApr = recommendedApr;
    }

    public String getRecommendation() {
        return recommendation;
    }

    public void setRecommendation(String recommendation) {
        this.recommendation = recommendation;
    }

    public Integer getFraudRiskScore() {
        return fraudRiskScore;
    }

    public void setFraudRiskScore(Integer fraudRiskScore) {
        this.fraudRiskScore = fraudRiskScore;
    }

    public String getFraudVerdict() {
        return fraudVerdict;
    }

    public void setFraudVerdict(String fraudVerdict) {
        this.fraudVerdict = fraudVerdict;
    }

    public String getFraudFlags() {
        return fraudFlags;
    }

    public void setFraudFlags(String fraudFlags) {
        this.fraudFlags = fraudFlags;
    }

    public LoanStatus getStatus() {
        return status;
    }

    public void setStatus(LoanStatus status) {
        this.status = status;
    }

    public String getDocumentText() {
        return documentText;
    }

    public void setDocumentText(String documentText) {
        this.documentText = documentText;
    }

    public String getAiExtractedData() {
        return aiExtractedData;
    }

    public void setAiExtractedData(String aiExtractedData) {
        this.aiExtractedData = aiExtractedData;
    }

    public String getAiSummary() {
        return aiSummary;
    }

    public void setAiSummary(String aiSummary) {
        this.aiSummary = aiSummary;
    }

    public String getDecisionNotes() {
        return decisionNotes;
    }

    public void setDecisionNotes(String decisionNotes) {
        this.decisionNotes = decisionNotes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
