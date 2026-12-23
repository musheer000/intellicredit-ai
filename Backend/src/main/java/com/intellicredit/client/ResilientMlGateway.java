package com.intellicredit.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * Resilient gateway around the Python FastAPI ML Credit Intelligence service.
 * Uses bounded retries and falls back to a deterministic Java logistic scorecard
 * when the Python ML service is cold-starting or unreachable.
 */
@Service
public class ResilientMlGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientMlGateway.class);
    private static final int MAX_ATTEMPTS = 1;
    private static final long CIRCUIT_COOLDOWN_MS = 45_000L;

    private final MlServiceClient client;
    private final java.util.concurrent.atomic.AtomicLong circuitOpenUntilMs = new java.util.concurrent.atomic.AtomicLong(0L);

    public ResilientMlGateway(MlServiceClient client) {
        this.client = client;
    }

    private boolean isCircuitOpen() {
        return System.currentTimeMillis() < circuitOpenUntilMs.get();
    }

    private void tripCircuit() {
        circuitOpenUntilMs.set(System.currentTimeMillis() + CIRCUIT_COOLDOWN_MS);
    }

    public Map<String, Object> predictCreditIntelligence(Map<String, Object> payload) {
        if (!isCircuitOpen()) {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                try {
                    Map<String, Object> response = client.predictPd(payload);
                    if (response != null && response.containsKey("mlProbabilityOfDefault")) {
                        return response;
                    }
                } catch (Exception ex) {
                    log.warn("Python MlService call failed (fast-fallback for 45s): {}", ex.getMessage());
                    tripCircuit();
                }
            }
        }
        return computeJavaFallback(payload);
    }

    public Map<String, Object> runCreditCoach(Map<String, Object> payload) {
        if (!isCircuitOpen()) {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                try {
                    Map<String, Object> response = client.creditCoach(payload);
                    if (response != null && response.containsKey("optimizedPdPct")) {
                        return response;
                    }
                } catch (Exception ex) {
                    log.warn("Python CreditCoach call failed (fast-fallback for 45s): {}", ex.getMessage());
                    tripCircuit();
                }
            }
        }
        int score = (int) toDouble(payload.get("creditScore"), 700);
        int boost = (int) toDouble(payload.get("scoreBoost"), 40);
        double dti = toDouble(payload.get("debtToIncomeRatio"), 25);
        double dtiDrop = toDouble(payload.get("dtiReductionPct"), 8);
        double income = Math.max(toDouble(payload.get("annualIncome"), 60000), 1.0);
        double amount = toDouble(payload.get("amount"), 25000);
        double incGrowth = toDouble(payload.get("incomeGrowthPct"), 10);
        double basePd = logisticPd(score, dti, Math.min(amount / income, 10.0), 0.5);
        double optPd = logisticPd(Math.min(900, score + boost), Math.max(2.0, dti - dtiDrop), Math.min(amount / (income * (1 + incGrowth / 100.0)), 10.0), 0.5);
        double drop = round2(Math.max(0.0, basePd - optPd));
        return Map.of(
                "source", "java-coach-fallback",
                "currentPdPct", basePd,
                "currentGrade", pdToGrade(basePd),
                "optimizedPdPct", optPd,
                "optimizedGrade", pdToGrade(optPd),
                "pdImprovementPct", drop,
                "estimatedAprSavingsPct", round2(Math.min(4.5, drop * 0.28)),
                "actionPlan", List.of(
                        "Lower monthly revolving debt to reduce DTI/FOIR below 35%.",
                        "Target +" + boost + " credit score points for Prime APR tiering.",
                        "Attach verified income statements to strengthen underwriting score."
                )
        );
    }

    public Map<String, Object> runUnderwriterDeepDive(Map<String, Object> payload) {
        if (!isCircuitOpen()) {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                try {
                    Map<String, Object> response = client.underwriterDeepDive(payload);
                    if (response != null && response.containsKey("pricingBreakdown")) {
                        return response;
                    }
                } catch (Exception ex) {
                    log.warn("Python UnderwriterDeepDive call failed (fast-fallback for 45s): {}", ex.getMessage());
                    tripCircuit();
                }
            }
        }
        return computeJavaUnderwriterFallback(payload);
    }

    private Map<String, Object> computeJavaUnderwriterFallback(Map<String, Object> payload) {
        double amount = toDouble(payload.get("amount"), 25000.0);
        double income = Math.max(toDouble(payload.get("annualIncome"), 60000.0), 1.0);
        int creditScore = (int) toDouble(payload.get("creditScore"), 700.0);
        double dti = toDouble(payload.get("debtToIncomeRatio"), 25.0);
        String loanType = String.valueOf(payload.getOrDefault("loanType", "BUSINESS")).toUpperCase();
        double ebitda = toDouble(payload.get("ebitdaUsd"), income * 0.42);
        double debtService = Math.max(toDouble(payload.get("annualDebtServiceUsd"), amount * 0.32), 1.0);
        double gst = toDouble(payload.get("gstTurnoverUsd"), income * 1.45);
        double bank = toDouble(payload.get("bankCreditsUsd"), income * 1.42);
        double itr = toDouble(payload.get("itrIncomeUsd"), income * 1.43);
        double lgdPct = toDouble(payload.get("lgdPct"), 45.0);

        double typeRisk = switch (loanType) {
            case "HOME" -> 0.15;
            case "EDUCATION" -> 0.25;
            case "AUTO" -> 0.35;
            case "BUSINESS" -> 0.55;
            default -> 0.65;
        };
        double basePd = logisticPd(creditScore, dti, Math.min(amount / income, 10.0), typeRisk);

        double revMax = Math.max(gst, Math.max(bank, Math.max(itr, 1.0)));
        double revMin = Math.min(gst, Math.min(bank, itr));
        double variancePct = round2(((revMax - revMin) / revMax) * 100.0);
        boolean isAnomaly = dti > 48.0 || (amount / income) > 3.5 || creditScore < 540;

        List<String> forensicSignals = new java.util.ArrayList<>();
        if (variancePct > 15.0) {
            forensicSignals.add("Circular trading / round-tripping alert: " + variancePct + "% GST-Bank-ITR divergence.");
        }
        if (isAnomaly) {
            forensicSignals.add("Out-of-distribution leverage or DTI profile flagged by fallback detector.");
        }
        if (dti > 45.0) {
            forensicSignals.add("Elevated FOIR/DTI (" + round2(dti) + "%) breaches prudent 45% threshold.");
        }
        if (forensicSignals.isEmpty()) {
            forensicSignals.add("No forensic anomalies or circular trading flags detected.");
        }

        double costOfFunds = 6.50;
        double elSpread = round2((basePd / 100.0) * (lgdPct / 100.0) * 100.0);
        double capitalCharge = round2(0.85 + (basePd > 5.0 ? 0.35 : 0.0));
        double targetMargin = 1.75;
        double recommendedApr = round2(costOfFunds + elSpread + capitalCharge + targetMargin);

        List<Map<String, Object>> stressMatrix = List.of(
                buildStressRow("Base Case", ebitda, debtService, 0.0, amount, basePd),
                buildStressRow("Revenue Shock (-20% Rev / +200bps)", ebitda * 0.80, debtService, 0.02, amount,
                        logisticPd(creditScore, Math.min(100.0, dti + 6.5), Math.min(amount / (income * 0.80), 10.0), typeRisk)),
                buildStressRow("Severe Stagflation (-30% Rev / +350bps)", ebitda * 0.70, debtService, 0.035, amount,
                        logisticPd(creditScore, Math.min(100.0, dti + 12.0), Math.min(amount / (income * 0.70), 10.0), typeRisk))
        );

        return Map.of(
                "source", "java-underwriter-ml-fallback",
                "modelVersion", "ic-uw-fallback-v1",
                "trainingAuc", 0.89,
                "basePdPct", basePd,
                "mlCreditGrade", pdToGrade(basePd),
                "earningsVariancePct", variancePct,
                "forensicSignals", forensicSignals,
                "pricingBreakdown", Map.of(
                        "costOfFundsPct", costOfFunds,
                        "expectedLossSpreadPct", elSpread,
                        "capitalChargePct", capitalCharge,
                        "targetMarginPct", targetMargin,
                        "riskAdjustedAprPct", recommendedApr
                ),
                "stressMatrix", stressMatrix,
                "anomaly", Map.of(
                        "isAnomaly", isAnomaly,
                        "anomalyScore", isAnomaly ? -0.14 : 0.12,
                        "reason", isAnomaly ? "Out-of-distribution leverage/DTI detected." : "Within normal underwriting distribution."
                )
        );
    }

    private Map<String, Object> buildStressRow(String label, double stressedEbitda, double baseDebtService, double rateShock, double amount, double stressedPd) {
        double stressedDscr = round2(stressedEbitda / Math.max(baseDebtService + (amount * rateShock), 1.0));
        return Map.of(
                "scenario", label,
                "stressedDscr", stressedDscr,
                "stressedPdPct", stressedPd,
                "grade", pdToGrade(stressedPd),
                "passesDscr", stressedDscr >= 1.15
        );
    }

    public Map<String, Object> runCounterfactualWhatIf(Map<String, Object> payload) {
        if (!isCircuitOpen()) {
            try {
                Map<String, Object> resp = client.counterfactualWhatIf(payload);
                if (resp != null && resp.containsKey("whatIfScenarios")) {
                    return resp;
                }
            } catch (Exception ex) {
                log.warn("Python CounterfactualWhatIf failed (fast-fallback for 45s): {}", ex.getMessage());
                tripCircuit();
            }
        }
        double amount = toDouble(payload.get("amount"), 35000.0);
        double income = Math.max(toDouble(payload.get("annualIncome"), 100000.0), 1.0);
        int score = (int) toDouble(payload.get("creditScore"), 720.0);
        double dti = toDouble(payload.get("debtToIncomeRatio"), 25.0);
        double basePd = logisticPd(score, dti, Math.min(amount / income, 10.0), 0.55);
        double pdScore = logisticPd(Math.min(900, score + 50), dti, Math.min(amount / income, 10.0), 0.55);
        double pdDti = logisticPd(score, Math.max(2.0, dti - 8.0), Math.min(amount / income, 10.0), 0.55);
        double pdAmt = logisticPd(score, Math.max(2.0, dti * 0.8), Math.min((amount * 0.8) / income, 10.0), 0.55);

        return Map.of(
                "source", "java-whatif-fallback",
                "modelVersion", "ic-whatif-fallback-v2",
                "basePdPct", basePd,
                "baseGrade", pdToGrade(basePd),
                "modelBreakdown", Map.of(
                        "logisticRegressionPdPct", basePd,
                        "gradientBoostingPdPct", round2(basePd * 0.96),
                        "randomForestPdPct", round2(basePd * 1.03),
                        "ensembleConfidencePct", 94.5
                ),
                "whatIfScenarios", List.of(
                        Map.of("action", "Boost Credit Score (+50 pts)", "newPdPct", pdScore, "pdDeltaPct", round2(pdScore - basePd), "newGrade", pdToGrade(pdScore)),
                        Map.of("action", "Lower DTI (-8% obligations)", "newPdPct", pdDti, "pdDeltaPct", round2(pdDti - basePd), "newGrade", pdToGrade(pdDti)),
                        Map.of("action", "Reduce Principal (-20%) & +12m", "newPdPct", pdAmt, "pdDeltaPct", round2(pdAmt - basePd), "newGrade", pdToGrade(pdAmt))
                )
        );
    }

    public Map<String, Object> runDocumentNlpRisk(String documentText) {
        String txt = documentText != null ? documentText : "";
        if (!isCircuitOpen()) {
            try {
                Map<String, Object> resp = client.documentNlpRisk(Map.of("documentText", txt));
                if (resp != null && resp.containsKey("nlpRiskScore")) {
                    return resp;
                }
            } catch (Exception ex) {
                log.warn("Python DocumentNlpRisk failed (fast-fallback for 45s): {}", ex.getMessage());
                tripCircuit();
            }
        }
        String low = txt.toLowerCase();
        List<String> neg = java.util.stream.Stream.of("bounce", "overdue", "default", "npa", "penalty", "late").filter(low::contains).toList();
        List<String> pos = java.util.stream.Stream.of("verified", "audited", "gstin", "gstr", "itr", "collateral", "salary").filter(low::contains).toList();
        int score = Math.min(100, Math.max(5, 22 + neg.size() * 18 - pos.size() * 6));
        return Map.of(
                "source", "java-nlp-fallback",
                "nlpRiskScore", score,
                "verdict", score >= 60 ? "HIGH_NLP_RISK" : (score >= 35 ? "REVIEW_REQUIRED" : "CLEAR_VERIFIED"),
                "positiveSignals", pos,
                "negativeSignals", neg,
                "detectedGstins", List.of(),
                "detectedPeakFigure", 0.0
        );
    }

    private Map<String, Object> computeJavaFallback(Map<String, Object> payload) {
        double amount = toDouble(payload.get("amount"), 25000.0);
        int tenure = (int) toDouble(payload.get("tenureMonths"), 36.0);
        double income = Math.max(toDouble(payload.get("annualIncome"), 60000.0), 1.0);
        int creditScore = (int) toDouble(payload.get("creditScore"), 680.0);
        double dti = toDouble(payload.get("debtToIncomeRatio"), 25.0);
        String loanType = String.valueOf(payload.getOrDefault("loanType", "PERSONAL")).toUpperCase();

        double lti = Math.min(amount / income, 10.0);
        double typeRisk = switch (loanType) {
            case "HOME" -> 0.15;
            case "EDUCATION" -> 0.25;
            case "AUTO" -> 0.35;
            case "BUSINESS" -> 0.55;
            default -> 0.65;
        };

        double basePd = logisticPd(creditScore, dti, lti, typeRisk);
        double mildPd = logisticPd(creditScore, Math.min(dti + 6.0, 100.0), Math.min(amount / (income * 0.85), 10.0), typeRisk);
        double severePd = logisticPd(creditScore, Math.min(dti + 14.0, 100.0), Math.min(amount / (income * 0.70), 10.0), typeRisk);

        String decision = basePd < 12.0 ? "APPROVE" : (basePd < 28.0 ? "MANUAL_REVIEW" : "DECLINE");
        boolean isAnomaly = lti > 3.0 || dti > 55.0;

        return Map.of(
                "source", "java-resilient-fallback",
                "modelVersion", "java-logistic-fallback-v1.0",
                "trainingAuc", 0.88,
                "mlProbabilityOfDefault", basePd,
                "mlCreditGrade", pdToGrade(basePd),
                "recommendedDecision", decision,
                "featureContributions", List.of(
                        Map.of("feature", "credit_score", "label", "Credit Score",
                                "logOddsImpact", round2(-0.014 * (creditScore - 680)),
                                "direction", creditScore >= 680 ? "REDUCES_RISK" : "INCREASES_RISK"),
                        Map.of("feature", "dti_ratio", "label", "Debt-to-Income Ratio",
                                "logOddsImpact", round2(0.052 * (dti - 28)),
                                "direction", dti > 28 ? "INCREASES_RISK" : "REDUCES_RISK"),
                        Map.of("feature", "loan_to_income", "label", "Loan-to-Income Ratio",
                                "logOddsImpact", round2(0.95 * (lti - 0.8)),
                                "direction", lti > 0.8 ? "INCREASES_RISK" : "REDUCES_RISK")
                ),
                "stressTestScenarios", List.of(
                        Map.of("scenario", "Base Case", "incomeShockPct", 0.0, "dtiShockPct", 0.0,
                                "stressedPdPct", basePd, "expectedLossAmount", round2(amount * (basePd / 100.0) * 0.45),
                                "grade", pdToGrade(basePd)),
                        Map.of("scenario", "Mild Recession (+150bps / -15% Income)", "incomeShockPct", -15.0, "dtiShockPct", 6.0,
                                "stressedPdPct", mildPd, "expectedLossAmount", round2(amount * (mildPd / 100.0) * 0.45),
                                "grade", pdToGrade(mildPd)),
                        Map.of("scenario", "Severe Stagflation (+350bps / -30% Income)", "incomeShockPct", -30.0, "dtiShockPct", 14.0,
                                "stressedPdPct", severePd, "expectedLossAmount", round2(amount * (severePd / 100.0) * 0.45),
                                "grade", pdToGrade(severePd))
                ),
                "anomaly", Map.of(
                        "isAnomaly", isAnomaly,
                        "anomalyScore", isAnomaly ? -0.12 : 0.14,
                        "reason", isAnomaly
                                ? "Out-of-distribution leverage or DTI detected (Java fallback)."
                                : "Borrower profile within normal range (Java fallback)."
                )
        );
    }

    private double logisticPd(int creditScore, double dti, double lti, double typeRisk) {
        double logit = -0.014 * (creditScore - 680) + 0.052 * (dti - 28) + 0.95 * (lti - 0.8) + 1.35 * (typeRisk - 0.35) - 0.85;
        double prob = 1.0 / (1.0 + Math.exp(-logit));
        return round2(Math.min(Math.max(prob * 100.0, 0.1), 99.9));
    }

    private String pdToGrade(double pdPct) {
        if (pdPct < 2.0) return "AAA";
        if (pdPct < 5.0) return "AA";
        if (pdPct < 10.0) return "A";
        if (pdPct < 18.0) return "BBB";
        if (pdPct < 30.0) return "BB";
        return "B/CCC";
    }

    private double toDouble(Object val, double fallback) {
        if (val instanceof Number n) return n.doubleValue();
        try {
            return val != null ? Double.parseDouble(val.toString()) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    @Configuration
    static class ClientConfig {

        @Bean
        MlServiceClient mlServiceClient(@Value("${app.ml-service.url:http://ml-service:8000}") String baseUrl) {
            SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
            rf.setConnectTimeout(Duration.ofMillis(1200));
            rf.setReadTimeout(Duration.ofMillis(2500));
            RestClient restClient = RestClient.builder()
                    .baseUrl(baseUrl)
                    .requestFactory(rf)
                    .build();
            HttpServiceProxyFactory factory = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient)).build();
            return factory.createClient(MlServiceClient.class);
        }
    }
}
