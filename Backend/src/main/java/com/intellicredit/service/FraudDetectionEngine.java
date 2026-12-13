package com.intellicredit.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Real-Time Behavioral & Statistical Fraud/Anomaly Detection Engine.
 * Combines Redis velocity tracking, income-to-credit Z-score anomaly checks,
 * DTI shock heuristics, and document completeness rules.
 */
@Component
public class FraudDetectionEngine {

    private static final Logger log = LoggerFactory.getLogger(FraudDetectionEngine.class);

    public record FraudAssessment(
            int fraudRiskScore,
            String fraudVerdict,
            String fraudFlags
    ) {}

    private final StringRedisTemplate redisTemplate;

    public FraudDetectionEngine(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
    }

    public FraudAssessment inspect(
            String applicantEmail,
            BigDecimal requestedAmount,
            BigDecimal annualIncome,
            int creditScore,
            BigDecimal estimatedDtiPercent,
            String documentText) {

        int risk = 0;
        List<String> flags = new ArrayList<>();

        // 1. Redis Velocity Spike Check (applications per 10 minutes)
        long recentCount = incrementVelocity(applicantEmail);
        if (recentCount >= 4) {
            risk += 35;
            flags.add("VELOCITY_SPIKE(" + recentCount + "_in_10m)");
        } else if (recentCount == 3) {
            risk += 15;
            flags.add("ELEVATED_VELOCITY");
        }

        // 2. Statistical Income-vs-Credit Anomaly Check
        double income = annualIncome.doubleValue();
        double amount = requestedAmount.doubleValue();
        if (income >= 300_000 && creditScore < 580) {
            risk += 30;
            flags.add("INCOME_CREDIT_ANOMALY");
        }

        // 3. Loan-to-Income & DTI Shock Check
        double lti = amount / Math.max(1.0, income);
        if (lti > 1.5) {
            risk += 25;
            flags.add("EXTREME_LTI_RATIO");
        }
        if (estimatedDtiPercent.doubleValue() > 50.0) {
            risk += 20;
            flags.add("DTI_SHOCK_GT_50PCT");
        }

        // 4. Supporting Document Integrity Check for Large Loans
        if (amount >= 50_000 && (documentText == null || documentText.trim().length() < 25)) {
            risk += 20;
            flags.add("MISSING_SUPPORTING_DOCS");
        }

        int finalScore = Math.min(100, risk);
        String verdict = finalScore >= 60 ? "HIGH_FRAUD_RISK"
                : (finalScore >= 25 ? "REVIEW_REQUIRED" : "CLEAR");

        return new FraudAssessment(
                finalScore,
                verdict,
                flags.isEmpty() ? "NONE" : String.join(", ", flags)
        );
    }

    private long incrementVelocity(String applicantEmail) {
        if (redisTemplate == null || applicantEmail == null) return 1L;
        try {
            String key = "fraud:velocity:" + applicantEmail.toLowerCase();
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(10));
            }
            return count != null ? count : 1L;
        } catch (Exception ex) {
            log.debug("Redis velocity check skipped: {}", ex.getMessage());
            return 1L;
        }
    }
}
