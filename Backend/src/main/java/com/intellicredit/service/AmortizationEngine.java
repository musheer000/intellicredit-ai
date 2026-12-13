package com.intellicredit.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Risk-Based Loan Amortization & +200bps Rate-Shock Stress-Test Engine.
 * Generates yearly principal/interest schedules and counter-offer guidance
 * aligned with POL-DTI-204 (43% maximum DTI ceiling).
 */
@Component
public class AmortizationEngine {

    public record YearlyBreakdown(
            int year,
            BigDecimal principalPaid,
            BigDecimal interestPaid,
            BigDecimal endingBalance
    ) {}

    public record SimulationResult(
            int intelliScore,
            String riskGrade,
            BigDecimal offeredApr,
            BigDecimal monthlyEmi,
            BigDecimal totalInterest,
            BigDecimal totalRepayment,
            BigDecimal baseDtiPercent,
            BigDecimal stressedDtiPercent,
            boolean passesStressTest,
            String counterOfferGuidance,
            List<YearlyBreakdown> schedule
    ) {}

    private final CreditScoringEngine creditScoringEngine;

    public AmortizationEngine(CreditScoringEngine creditScoringEngine) {
        this.creditScoringEngine = creditScoringEngine;
    }

    public SimulationResult simulate(
            BigDecimal principal,
            int termMonths,
            String loanPurpose,
            BigDecimal annualIncome,
            int creditScore) {

        CreditScoringEngine.CreditAssessment assessment =
                creditScoringEngine.evaluate(principal, termMonths, loanPurpose, annualIncome, creditScore);

        double p = principal.doubleValue();
        double annualRate = assessment.recommendedApr().doubleValue() / 100.0;
        double emi = computeEmi(p, annualRate, termMonths);
        double totalRepay = emi * termMonths;
        double totalInt = Math.max(0.0, totalRepay - p);

        double monthlyIncome = Math.max(1.0, annualIncome.doubleValue() / 12.0);
        double baseDti = (emi / monthlyIncome) * 100.0;

        // +200 bps (2.0%) rate-shock stress test
        double stressedEmi = computeEmi(p, annualRate + 0.02, termMonths);
        double stressedDti = (stressedEmi / monthlyIncome) * 100.0;
        boolean passesStress = stressedDti <= 43.0;

        String counterOffer = buildCounterOffer(p, annualRate, termMonths, monthlyIncome, baseDti, stressedDti);

        List<YearlyBreakdown> schedule = buildYearlySchedule(p, annualRate, termMonths, emi);

        return new SimulationResult(
                assessment.intelliScore(),
                assessment.riskGrade(),
                assessment.recommendedApr(),
                bd(emi),
                bd(totalInt),
                bd(totalRepay),
                bd(baseDti),
                bd(stressedDti),
                passesStress,
                counterOffer,
                schedule
        );
    }

    private double computeEmi(double principal, double annualRate, int months) {
        double r = annualRate / 12.0;
        double factor = Math.pow(1 + r, months);
        return (principal * r * factor) / Math.max(1e-9, factor - 1.0);
    }

    private String buildCounterOffer(
            double principal,
            double annualRate,
            int termMonths,
            double monthlyIncome,
            double baseDti,
            double stressedDti) {
        if (stressedDti <= 43.0) {
            return "Passes +200 bps rate-shock stress test within POL-DTI-204 (43% ceiling).";
        }
        double maxSafeEmi = monthlyIncome * 0.43;
        double r = (annualRate + 0.02) / 12.0;
        // Max safe principal at current term under +200bps stress
        double factor = Math.pow(1 + r, termMonths);
        double maxSafePrincipal = maxSafeEmi * (factor - 1.0) / (r * factor);
        return String.format(
                "Stressed DTI (%.1f%%) exceeds 43%% ceiling. Recommended counter-offer: cap principal at $%,.0f or extend term.",
                stressedDti, Math.max(1000.0, maxSafePrincipal)
        );
    }

    private List<YearlyBreakdown> buildYearlySchedule(double principal, double annualRate, int termMonths, double emi) {
        List<YearlyBreakdown> years = new ArrayList<>();
        double r = annualRate / 12.0;
        double balance = principal;
        double yrPrincipal = 0.0;
        double yrInterest = 0.0;

        for (int m = 1; m <= termMonths; m++) {
            double interest = balance * r;
            double principalPart = Math.min(balance, emi - interest);
            balance = Math.max(0.0, balance - principalPart);
            yrPrincipal += principalPart;
            yrInterest += interest;

            if (m % 12 == 0 || m == termMonths) {
                int yearNum = (int) Math.ceil(m / 12.0);
                years.add(new YearlyBreakdown(yearNum, bd(yrPrincipal), bd(yrInterest), bd(balance)));
                yrPrincipal = 0.0;
                yrInterest = 0.0;
            }
        }
        return years;
    }

    private BigDecimal bd(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
