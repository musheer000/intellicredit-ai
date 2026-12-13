package com.intellicredit.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Multi-factor Credit Intelligence & Loan Amortization Risk Scoring Engine.
 * Computes an explainable IntelliScore (0-100), Risk Grade, DTI %, and Recommended APR.
 */
@Component
public class CreditScoringEngine {

    public record CreditAssessment(
            int intelliScore,
            String riskGrade,
            BigDecimal estimatedDtiPercent,
            BigDecimal recommendedApr,
            String recommendation
    ) {}

    public CreditAssessment evaluate(
            BigDecimal requestedAmount,
            int termMonths,
            String loanPurpose,
            BigDecimal annualIncome,
            int creditScore) {

        // 1. Credit Score Component (0 - 45 points)
        double normalizedCredit = Math.max(0.0, Math.min(1.0, (creditScore - 300.0) / 550.0));
        double creditPoints = normalizedCredit * 45.0;

        // 2. Amortization Stress-Test & DTI Component (0 - 35 points)
        double baseRate = creditScore >= 740 ? 0.065 : (creditScore >= 680 ? 0.095 : 0.145);
        double monthlyRate = baseRate / 12.0;
        double principal = requestedAmount.doubleValue();
        double factor = Math.pow(1 + monthlyRate, termMonths);
        double estimatedMonthlyPayment = (principal * monthlyRate * factor) / Math.max(1e-9, factor - 1);

        double monthlyIncome = Math.max(1.0, annualIncome.doubleValue() / 12.0);
        double dtiPercent = (estimatedMonthlyPayment / monthlyIncome) * 100.0;

        double dtiPoints;
        if (dtiPercent <= 15.0) {
            dtiPoints = 35.0;
        } else if (dtiPercent <= 35.0) {
            dtiPoints = 35.0 - ((dtiPercent - 15.0) * 0.75);
        } else if (dtiPercent <= 50.0) {
            dtiPoints = 20.0 - ((dtiPercent - 35.0) * 1.1);
        } else {
            dtiPoints = 0.0;
        }

        // 3. Loan-to-Income & Term Resilience Component (0 - 20 points)
        double lti = principal / Math.max(1.0, annualIncome.doubleValue());
        double ltiPoints = lti <= 0.3 ? 12.0 : (lti <= 0.6 ? 8.0 : (lti <= 1.0 ? 4.0 : 1.0));
        double purposePoints = isProductivePurpose(loanPurpose) ? 8.0 : 5.0;

        int intelliScore = (int) Math.round(Math.max(0, Math.min(100, creditPoints + dtiPoints + ltiPoints + purposePoints)));

        String riskGrade;
        BigDecimal recommendedApr;
        String recommendation;

        if (intelliScore >= 82 && dtiPercent <= 36.0) {
            riskGrade = "AAA";
            recommendedApr = BigDecimal.valueOf(6.25);
            recommendation = "AUTO_APPROVE";
        } else if (intelliScore >= 68 && dtiPercent <= 43.0) {
            riskGrade = "A";
            recommendedApr = BigDecimal.valueOf(8.50);
            recommendation = "STANDARD_UNDERWRITE";
        } else if (intelliScore >= 50) {
            riskGrade = "BBB";
            recommendedApr = BigDecimal.valueOf(12.25);
            recommendation = "MANUAL_UNDERWRITE";
        } else {
            riskGrade = "HIGH_RISK";
            recommendedApr = BigDecimal.valueOf(17.90);
            recommendation = "DECLINE_RISK";
        }

        return new CreditAssessment(
                intelliScore,
                riskGrade,
                BigDecimal.valueOf(dtiPercent).round(new MathContext(4, RoundingMode.HALF_UP)),
                recommendedApr.setScale(2, RoundingMode.HALF_UP),
                recommendation
        );
    }

    private boolean isProductivePurpose(String purpose) {
        if (purpose == null) return false;
        String lower = purpose.toLowerCase();
        return lower.contains("sme") || lower.contains("expansion")
                || lower.contains("equipment") || lower.contains("working capital")
                || lower.contains("home");
    }
}
