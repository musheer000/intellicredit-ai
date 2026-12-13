package com.intellicredit.dto;

import com.intellicredit.domain.LoanStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

public class LoanDtos {

    public record CreateLoanRequest(
            @NotNull @DecimalMin("1000.00") @DecimalMax("5000000.00") BigDecimal requestedAmount,
            @NotNull @Min(6) @Max(360) Integer termMonths,
            @NotBlank @Size(min = 3, max = 120) String loanPurpose,
            @NotNull @DecimalMin("1000.00") @DecimalMax("50000000.00") BigDecimal annualIncome,
            @NotNull @Min(300) @Max(850) Integer creditScore,
            @Size(max = 5000) String documentText
    ) {}

    public record AssignOfficerRequest(@NotNull Long officerId) {}

    public record DecisionRequest(
            @NotNull LoanStatus status,
            @Size(max = 500) String decisionNotes
    ) {}

    public record LoanResponse(
            Long id,
            Long applicantId,
            String applicantName,
            String applicantEmail,
            Long assignedOfficerId,
            String assignedOfficerName,
            BigDecimal requestedAmount,
            Integer termMonths,
            String loanPurpose,
            BigDecimal annualIncome,
            Integer creditScore,
            Integer intelliScore,
            String riskGrade,
            BigDecimal estimatedDtiPercent,
            BigDecimal recommendedApr,
            String recommendation,
            Integer fraudRiskScore,
            String fraudVerdict,
            String fraudFlags,
            LoanStatus status,
            String aiExtractedData,
            String aiSummary,
            String decisionNotes,
            Instant createdAt,
            Instant updatedAt
    ) implements Serializable {}

    public record AuditLogResponse(
            Long id,
            Long loanId,
            String actorEmail,
            String action,
            String details,
            Instant createdAt
    ) {}

    public record LoanPortfolioSummary(
            long totalApplications,
            long approvedCount,
            long underReviewCount,
            double averageIntelliScore,
            BigDecimal totalApprovedVolume
    ) {}

    public record PortfolioAnalytics(
            java.util.Map<String, Long> byRiskTier,
            java.util.Map<String, Long> byStatus,
            java.util.Map<String, Long> byFraudVerdict
    ) {}
}
