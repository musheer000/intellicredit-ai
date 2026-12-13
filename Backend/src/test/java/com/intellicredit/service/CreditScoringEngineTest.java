package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CreditScoringEngineTest {

    private final CreditScoringEngine engine = new CreditScoringEngine();

    @Test
    void primeApplicantGetsAaaGradeAndAutoApprove() {
        var result = engine.evaluate(
                new BigDecimal("25000.00"),
                36,
                "SME Equipment Expansion",
                new BigDecimal("140000.00"),
                790
        );

        assertThat(result.intelliScore()).isGreaterThanOrEqualTo(82);
        assertThat(result.riskGrade()).isEqualTo("AAA");
        assertThat(result.recommendation()).isEqualTo("AUTO_APPROVE");
        assertThat(result.estimatedDtiPercent()).isLessThan(new BigDecimal("15.0"));
    }

    @Test
    void highRiskApplicantGetsDeclineRecommendation() {
        var result = engine.evaluate(
                new BigDecimal("90000.00"),
                24,
                "Personal",
                new BigDecimal("30000.00"),
                510
        );

        assertThat(result.intelliScore()).isLessThan(50);
        assertThat(result.riskGrade()).isEqualTo("HIGH_RISK");
        assertThat(result.recommendation()).isEqualTo("DECLINE_RISK");
    }
}
