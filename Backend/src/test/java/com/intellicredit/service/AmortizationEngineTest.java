package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AmortizationEngineTest {

    private final AmortizationEngine engine = new AmortizationEngine(new CreditScoringEngine());

    @Test
    void primeLoan_completesScheduleAndPassesStressTest() {
        var res = engine.simulate(
                new BigDecimal("36000.00"),
                36,
                "SME Equipment Expansion",
                new BigDecimal("120000.00"),
                760
        );

        assertThat(res.passesStressTest()).isTrue();
        assertThat(res.schedule()).hasSize(3);
        assertThat(res.schedule().get(2).endingBalance()).isEqualByComparingTo("0.00");
        assertThat(res.totalInterest()).isPositive();
    }

    @Test
    void overLeveragedLoan_failsStressTestWithCounterOffer() {
        var res = engine.simulate(
                new BigDecimal("180000.00"),
                24,
                "Personal",
                new BigDecimal("60000.00"),
                620
        );

        assertThat(res.passesStressTest()).isFalse();
        assertThat(res.stressedDtiPercent()).isGreaterThan(new BigDecimal("43.0"));
        assertThat(res.counterOfferGuidance()).contains("counter-offer");
    }
}
