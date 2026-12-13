package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ExpectedLossEngineTest {

    private final ExpectedLossEngine engine = new ExpectedLossEngine();

    @Test
    void primeLoan_hasLowPdPositiveRarocAndCapitalEfficient() {
        LoanResponse prime = new LoanResponse(
                1L, 1L, "Alex", "alex@test.com", null, null,
                new BigDecimal("40000.00"), 36, "SME Equipment Expansion",
                new BigDecimal("140000.00"), 780, 90, "AAA",
                new BigDecimal("10.50"), new BigDecimal("6.25"), "AUTO_APPROVE",
                0, "CLEAR", "NONE", LoanStatus.SUBMITTED,
                null, null, null, Instant.now(), Instant.now()
        );

        var res = engine.simulate(prime, 100L);

        assertThat(res.probabilityOfDefaultPct()).isLessThan(new BigDecimal("2.00"));
        assertThat(res.lossGivenDefaultPct()).isEqualByComparingTo("40.00");
        assertThat(res.creditVar99()).isGreaterThanOrEqualTo(res.expectedCreditLoss());
        assertThat(res.rarocPercent()).isGreaterThan(new BigDecimal("14.00"));
        assertThat(res.capitalVerdict()).isEqualTo("CAPITAL_EFFICIENT");
    }

    @Test
    void subprimeHighFraudLoan_hasHighPdAndCapitalDilutive() {
        LoanResponse risky = new LoanResponse(
                2L, 2L, "Risk", "risk@test.com", null, null,
                new BigDecimal("120000.00"), 24, "Personal",
                new BigDecimal("50000.00"), 510, 25, "HIGH_RISK",
                new BigDecimal("55.00"), new BigDecimal("17.90"), "DECLINE_RISK",
                85, "HIGH_FRAUD_RISK", "INCOME_CREDIT_ANOMALY", LoanStatus.SUBMITTED,
                null, null, null, Instant.now(), Instant.now()
        );

        var res = engine.simulate(risky, 100L);

        assertThat(res.probabilityOfDefaultPct()).isGreaterThan(new BigDecimal("25.00"));
        assertThat(res.creditVar99()).isGreaterThan(res.expectedCreditLoss());
        assertThat(res.capitalVerdict()).isEqualTo("CAPITAL_DILUTIVE");
    }
}
