package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CounterOfferEngineTest {

    private final CounterOfferEngine engine = new CounterOfferEngine();

    @Test
    void generatesThreeRestructuringOptionsForHighFoirLoan() {
        var plan = engine.generatePlan(
                10L,
                new BigDecimal("100000"),
                24,
                new BigDecimal("72000"),
                11.5,
                78.0
        );

        assertThat(plan.alreadyEligible()).isFalse();
        assertThat(plan.options()).hasSize(3);
        assertThat(plan.options().get(0).resultingFoirPercent()).isLessThanOrEqualTo(40.5);
        assertThat(plan.options().get(1).suggestedTermMonths()).isGreaterThan(24);
    }

    @Test
    void marksPrimeLowFoirLoanAsAlreadyEligible() {
        var plan = engine.generatePlan(
                11L,
                new BigDecimal("25000"),
                36,
                new BigDecimal("150000"),
                6.25,
                15.0
        );

        assertThat(plan.alreadyEligible()).isTrue();
        assertThat(plan.options()).hasSize(3);
    }
}
