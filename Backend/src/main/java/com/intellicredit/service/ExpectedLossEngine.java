package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * Basel III / IFRS 9 Quantitative Credit Risk Engine.
 * Computes Logistic Probability of Default (PD), Loss Given Default (LGD),
 * 1,000-trial Monte Carlo Credit VaR (99%), Expected Shortfall (CVaR),
 * and Risk-Adjusted Return on Capital (RAROC).
 */
@Component
public class ExpectedLossEngine {

    private static final int MONTE_CARLO_TRIALS = 10_000;
    private static final double SYSTEMATIC_FACTOR_RHO = 0.20;
    private static final double COST_OF_FUNDS = 0.038;

    public record RiskSimulationResult(
            Long loanId,
            BigDecimal probabilityOfDefaultPct,
            BigDecimal lossGivenDefaultPct,
            BigDecimal exposureAtDefault,
            BigDecimal expectedCreditLoss,
            BigDecimal creditVar99,
            BigDecimal expectedShortfall99,
            BigDecimal rarocPercent,
            String capitalVerdict
    ) {}

    public RiskSimulationResult simulate(LoanResponse loan) {
        return simulate(loan, 42L + (loan.id() != null ? loan.id() : 0L));
    }

    public RiskSimulationResult simulate(LoanResponse loan, long seed) {
        double ead = loan.requestedAmount().doubleValue();
        double dti = loan.estimatedDtiPercent().doubleValue();
        int creditScore = loan.creditScore();
        int fraudScore = loan.fraudRiskScore() != null ? loan.fraudRiskScore() : 0;

        // 1. Calibrated Logistic PD Model
        double z = -4.2
                + (700.0 - creditScore) * 0.014
                + Math.max(0.0, dti - 25.0) * 0.045
                + (fraudScore * 0.025);
        double pd = 1.0 / (1.0 + Math.exp(-z));
        pd = Math.max(0.002, Math.min(0.65, pd));

        // 2. Collateral-adjusted LGD
        double lgd = estimateLgd(loan.loanPurpose());

        // 3. Single-Factor Gaussian Copula Monte Carlo Simulation (1,000 trials)
        Random rng = new Random(seed);
        double[] losses = new double[MONTE_CARLO_TRIALS];
        double defaultThreshold = inverseNormalApprox(pd);
        double sqrtRho = Math.sqrt(SYSTEMATIC_FACTOR_RHO);
        double sqrtOneMinusRho = Math.sqrt(1.0 - SYSTEMATIC_FACTOR_RHO);

        for (int i = 0; i < MONTE_CARLO_TRIALS; i++) {
            double macroShock = rng.nextGaussian();
            double idioShock = rng.nextGaussian();
            double latentAsset = sqrtRho * macroShock + sqrtOneMinusRho * idioShock;

            if (latentAsset < defaultThreshold) {
                // Stochastic LGD severity perturbation around base LGD
                double stressedLgd = Math.max(0.15, Math.min(0.95, lgd + 0.08 * Math.abs(macroShock)));
                losses[i] = ead * stressedLgd;
            } else {
                // Mark-to-market migration loss under severe macro downturn
                losses[i] = macroShock < -1.5 ? ead * pd * lgd * 0.5 : 0.0;
            }
        }

        Arrays.sort(losses);
        double ecl = pd * lgd * ead;
        int varIdx = (int) Math.floor(0.99 * (MONTE_CARLO_TRIALS - 1));
        double var99 = Math.max(ecl, losses[varIdx]);

        double tailSum = 0.0;
        int tailCount = 0;
        for (int i = varIdx; i < MONTE_CARLO_TRIALS; i++) {
            tailSum += losses[i];
            tailCount++;
        }
        double cvar99 = tailCount > 0 ? tailSum / tailCount : var99;

        // 4. Risk-Adjusted Return on Capital (RAROC)
        double apr = loan.recommendedApr().doubleValue() / 100.0;
        double netSpreadIncome = ead * Math.max(0.0, apr - COST_OF_FUNDS);
        double economicCapital = Math.max(ead * 0.08, var99 - ecl);
        double raroc = ((netSpreadIncome - ecl) / Math.max(1.0, economicCapital)) * 100.0;

        String verdict = raroc >= 14.0 ? "CAPITAL_EFFICIENT"
                : (raroc >= 4.0 ? "MARGINAL_SPREAD" : "CAPITAL_DILUTIVE");

        return new RiskSimulationResult(
                loan.id(),
                bd(pd * 100.0),
                bd(lgd * 100.0),
                bd(ead),
                bd(ecl),
                bd(var99),
                bd(cvar99),
                bd(raroc),
                verdict
        );
    }

    private double estimateLgd(String purpose) {
        if (purpose == null) return 0.55;
        String lower = purpose.toLowerCase();
        if (lower.contains("home") || lower.contains("mortgage")) return 0.25;
        if (lower.contains("equipment") || lower.contains("sme") || lower.contains("expansion")) return 0.40;
        return 0.60;
    }

    // Acklam's rational approximation for inverse standard normal CDF
    private double inverseNormalApprox(double p) {
        double[] a = {-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02,
                1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00};
        double[] b = {-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02,
                6.680131188771972e+01, -1.328068155288572e+01};
        double[] c = {-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00,
                -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00};
        double[] d = {7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00};

        double pLow = 0.02425;
        double pHigh = 1 - pLow;
        if (p < pLow) {
            double q = Math.sqrt(-2 * Math.log(p));
            return (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                    / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1);
        } else if (p <= pHigh) {
            double q = p - 0.5;
            double r = q * q;
            return (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q
                    / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1);
        } else {
            double q = Math.sqrt(-2 * Math.log(1 - p));
            return -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                    / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1);
        }
    }

    private BigDecimal bd(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
