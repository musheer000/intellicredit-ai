package com.intellicredit.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResilientMlGatewayTest {

    @Test
    void returnsPythonResponseWhenAvailable() {
        MlServiceClient client = mock(MlServiceClient.class);
        when(client.predictPd(any())).thenReturn(Map.of(
                "source", "python-ml-service",
                "mlProbabilityOfDefault", 4.25,
                "mlCreditGrade", "AA"
        ));

        ResilientMlGateway gateway = new ResilientMlGateway(client);
        Map<String, Object> result = gateway.predictCreditIntelligence(Map.of(
                "amount", 25000,
                "tenureMonths", 36,
                "annualIncome", 120000,
                "creditScore", 780,
                "debtToIncomeRatio", 15.0,
                "loanType", "HOME"
        ));

        assertThat(result.get("source")).isEqualTo("python-ml-service");
        assertThat(result.get("mlCreditGrade")).isEqualTo("AA");
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToJavaScorecardWhenPythonServiceUnavailable() {
        MlServiceClient client = mock(MlServiceClient.class);
        when(client.predictPd(any())).thenThrow(new RuntimeException("Connection refused"));

        ResilientMlGateway gateway = new ResilientMlGateway(client);
        Map<String, Object> result = gateway.predictCreditIntelligence(Map.of(
                "amount", 50000,
                "tenureMonths", 36,
                "annualIncome", 100000,
                "creditScore", 740,
                "debtToIncomeRatio", 20.0,
                "loanType", "PERSONAL"
        ));

        assertThat(result.get("source")).isEqualTo("java-resilient-fallback");
        assertThat((Double) result.get("mlProbabilityOfDefault")).isBetween(0.1, 99.9);
        assertThat((List<?>) result.get("stressTestScenarios")).hasSize(3);
    }
}
