package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Computes mathematically optimal loan counter-offers (eligible principal,
 * extended tenure, and co-applicant income boost) so borderline or high-FOIR
 * applications can be restructured instead of rejected outright.
 */
@Service
public class CounterOfferEngine {

    private static final double TARGET_FOIR_PCT = 40.0;
    private static final double USD_TO_INR = 84.0;

    public record CounterOfferOption(
            String optionType,
            String title,
            BigDecimal suggestedAmountUsd,
            BigDecimal suggestedAmountInr,
            int suggestedTermMonths,
            double estimatedAprPercent,
            BigDecimal estimatedEmiUsd,
            double resultingFoirPercent,
            String rationale
    ) {}

    public record CounterOfferPlan(
            Long loanId,
            boolean alreadyEligible,
            double currentFoirPercent,
            double targetFoirPercent,
            String summary,
            List<CounterOfferOption> options
    ) {}

    public CounterOfferPlan generatePlan(LoanResponse loan) {
        return generatePlan(
                loan.id(),
                loan.requestedAmount(),
                loan.termMonths(),
                loan.annualIncome(),
                loan.recommendedApr() != null ? loan.recommendedApr().doubleValue() : 10.5,
                loan.estimatedDtiPercent() != null ? loan.estimatedDtiPercent().doubleValue() : 30.0
        );
    }

    public CounterOfferPlan generatePlan(
            Long loanId,
            BigDecimal requestedAmount,
            int termMonths,
            BigDecimal annualIncome,
            double aprPercent,
            double currentFoirPercent) {

        double monthlyIncome = Math.max(annualIncome.doubleValue() / 12.0, 1.0);
        double maxAffordableEmi = monthlyIncome * (TARGET_FOIR_PCT / 100.0);
        double r = (aprPercent / 100.0) / 12.0;

        boolean eligible = currentFoirPercent <= TARGET_FOIR_PCT;
        double reqAmount = requestedAmount.doubleValue();

        // Option 1: Max eligible principal at requested tenure keeping FOIR <= 40%
        double maxPrincipal = invertPrincipal(maxAffordableEmi, r, termMonths);
        double opt1Amount = Math.min(reqAmount, Math.max(1000.0, Math.floor(maxPrincipal / 100.0) * 100.0));
        double opt1Emi = calcEmi(opt1Amount, r, termMonths);
        double opt1Foir = round2((opt1Emi / monthlyIncome) * 100.0);

        // Option 2: Extended tenure keeping requested principal (step up in 12-month increments up to 360)
        int opt2Tenure = termMonths;
        for (int m = Math.max(termMonths, 12); m <= 360; m += 12) {
            if (calcEmi(reqAmount, r, m) <= maxAffordableEmi) {
                opt2Tenure = m;
                break;
            }
            opt2Tenure = 360;
        }
        double opt2Emi = calcEmi(reqAmount, r, opt2Tenure);
        double opt2Foir = round2((opt2Emi / monthlyIncome) * 100.0);

        // Option 3: Co-applicant / step-up income option (10% lower principal + +24m tenure)
        double opt3Amount = Math.max(1000.0, Math.round(reqAmount * 0.85 / 100.0) * 100.0);
        int opt3Tenure = Math.min(360, termMonths + 24);
        double opt3Emi = calcEmi(opt3Amount, r, opt3Tenure);
        double opt3Foir = round2((opt3Emi / monthlyIncome) * 100.0);

        String summary = eligible
                ? String.format("Application is already within %.0f%% prudent FOIR (current %.2f%%); balanced restructuring options shown below.", TARGET_FOIR_PCT, currentFoirPercent)
                : String.format("Current FOIR %.2f%% exceeds %.0f%% prudent threshold; 3 structured counter-offers generated.", currentFoirPercent, TARGET_FOIR_PCT);

        return new CounterOfferPlan(
                loanId,
                eligible,
                round2(currentFoirPercent),
                TARGET_FOIR_PCT,
                summary,
                List.of(
                        toOption("LOWER_PRINCIPAL", "Right-Sized Principal (Same Tenure)", opt1Amount, termMonths, aprPercent, opt1Emi, opt1Foir,
                                "Adjusts sanctioned principal to keep monthly EMI within 40% FOIR."),
                        toOption("EXTENDED_TENURE", "Extended Tenure (Full Principal)", reqAmount, opt2Tenure, aprPercent, opt2Emi, opt2Foir,
                                "Extends repayment horizon to lower monthly installment burden."),
                        toOption("HYBRID_RESTRUCTURE", "Hybrid Restructure (85% Principal + 24m)", opt3Amount, opt3Tenure, aprPercent, opt3Emi, opt3Foir,
                                "Balances 15% margin contribution with a 24-month tenure extension.")
                )
        );
    }

    private CounterOfferOption toOption(
            String type, String title, double amountUsd, int months, double apr, double emiUsd, double foir, String rationale) {
        return new CounterOfferOption(
                type,
                title,
                bd(amountUsd),
                bd(amountUsd * USD_TO_INR),
                months,
                round2(apr),
                bd(emiUsd),
                foir,
                rationale
        );
    }

    private double calcEmi(double principal, double monthlyRate, int months) {
        if (monthlyRate <= 0) return principal / Math.max(months, 1);
        double factor = Math.pow(1.0 + monthlyRate, months);
        return (principal * monthlyRate * factor) / Math.max(1e-9, factor - 1.0);
    }

    private double invertPrincipal(double targetEmi, double monthlyRate, int months) {
        if (monthlyRate <= 0) return targetEmi * months;
        double factor = Math.pow(1.0 + monthlyRate, months);
        return targetEmi * (factor - 1.0) / (monthlyRate * factor);
    }

    private BigDecimal bd(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
