package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

class FraudDetectionEngineTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<StringRedisTemplate> emptyRedis = mock(ObjectProvider.class);

    @Test
    void clearApplication_returnsClearVerdict() {
        when(emptyRedis.getIfAvailable()).thenReturn(null);
        FraudDetectionEngine engine = new FraudDetectionEngine(emptyRedis);

        var res = engine.inspect(
                "clean@example.com",
                new BigDecimal("25000.00"),
                new BigDecimal("120000.00"),
                760,
                new BigDecimal("10.5"),
                "Verified W-2 and two recent pay stubs attached."
        );

        assertThat(res.fraudVerdict()).isEqualTo("CLEAR");
        assertThat(res.fraudRiskScore()).isZero();
        assertThat(res.fraudFlags()).isEqualTo("NONE");
    }

    @Test
    void anomalousApplication_flagsHighFraudRisk() {
        when(emptyRedis.getIfAvailable()).thenReturn(null);
        FraudDetectionEngine engine = new FraudDetectionEngine(emptyRedis);

        var res = engine.inspect(
                "risky@example.com",
                new BigDecimal("600000.00"),
                new BigDecimal("350000.00"),
                520,
                new BigDecimal("62.0"),
                "short"
        );

        assertThat(res.fraudVerdict()).isEqualTo("HIGH_FRAUD_RISK");
        assertThat(res.fraudRiskScore()).isGreaterThanOrEqualTo(60);
        assertThat(res.fraudFlags()).contains("INCOME_CREDIT_ANOMALY", "EXTREME_LTI_RATIO", "DTI_SHOCK_GT_50PCT", "MISSING_SUPPORTING_DOCS");
    }
}
