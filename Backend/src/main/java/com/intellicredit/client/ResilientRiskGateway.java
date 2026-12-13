package com.intellicredit.client;

import java.time.Duration;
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
 * Built-in Resilience wrapper (connect/read timeouts, bounded retry, and fallback)
 * around the declarative @HttpExchange RiskServiceClient.
 */
@Service
public class ResilientRiskGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientRiskGateway.class);
    private static final int MAX_ATTEMPTS = 2;

    private final RiskServiceClient client;

    public ResilientRiskGateway(RiskServiceClient client) {
        this.client = client;
    }

    public Map<String, Object> fetchLoanRiskEvents(Long loanId) {
        Map<String, Object> payload = Map.of(
                "query", "query($id: ID!) { loanRiskEvents(loanId: $id) { loanId eventType status message timestamp } }",
                "variables", Map.of("id", String.valueOf(loanId))
        );

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                Map<String, Object> resp = client.queryGraphQl(payload);
                if (resp != null && resp.containsKey("data")) {
                    return Map.of("source", "risk-service-graphql", "data", resp.get("data"));
                }
            } catch (Exception ex) {
                log.warn("RiskService declarative call attempt {}/{} failed: {}", attempt, MAX_ATTEMPTS, ex.getMessage());
            }
        }
        return Map.of("source", "resilient-fallback", "data", Map.of("loanRiskEvents", java.util.List.of()));
    }

    @Configuration
    static class ClientConfig {

        @Bean
        RiskServiceClient riskServiceClient(@Value("${app.risk-service.url:http://risk-service:8082}") String baseUrl) {
            SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
            rf.setConnectTimeout(Duration.ofSeconds(2));
            rf.setReadTimeout(Duration.ofSeconds(3));
            RestClient restClient = RestClient.builder()
                    .baseUrl(baseUrl)
                    .requestFactory(rf)
                    .build();
            HttpServiceProxyFactory factory = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient)).build();
            return factory.createClient(RiskServiceClient.class);
        }
    }
}
