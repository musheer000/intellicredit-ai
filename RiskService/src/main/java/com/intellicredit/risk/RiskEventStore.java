package com.intellicredit.risk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

/**
 * CQRS Read-Model Store populated asynchronously from Apache Kafka loan events.
 */
@Service
public class RiskEventStore {

    private static final Logger log = LoggerFactory.getLogger(RiskEventStore.class);

    public record RiskEventItem(
            String loanId,
            String eventType,
            String status,
            String actorEmail,
            String message,
            String timestamp
    ) {}

    public record PortfolioRiskSnapshot(
            int totalEventsProcessed,
            int uniqueLoansTracked,
            int fraudAlertsDetected,
            int approvedCount,
            int rejectedCount,
            List<RiskEventItem> recentEvents
    ) {}

    private final ObjectMapper objectMapper;
    private final Map<String, List<RiskEventItem>> eventsByLoan = new ConcurrentHashMap<>();
    private final List<RiskEventItem> recent = new CopyOnWriteArrayList<>();
    private final AtomicInteger totalEvents = new AtomicInteger(0);
    private final AtomicInteger fraudAlerts = new AtomicInteger(0);
    private final Map<String, String> latestStatusByLoan = new ConcurrentHashMap<>();

    public RiskEventStore(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.kafka.topics.loan-events}", groupId = "intellicredit-risk-ms-group")
    public void consumeLoanEvent(String rawJson) {
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            String loanId = node.path("loanId").asText("0");
            String eventType = node.path("eventType").asText("UNKNOWN");
            String status = node.path("status").asText("UNKNOWN");
            String actorEmail = node.path("actorEmail").asText("system");
            String message = node.path("message").asText("");
            String timestamp = node.path("timestamp").asText("");

            RiskEventItem item = new RiskEventItem(loanId, eventType, status, actorEmail, message, timestamp);
            eventsByLoan.computeIfAbsent(loanId, k -> new CopyOnWriteArrayList<>()).add(item);
            recent.add(0, item);
            if (recent.size() > 25) {
                recent.remove(recent.size() - 1);
            }
            totalEvents.incrementAndGet();
            latestStatusByLoan.put(loanId, status);
            if ("FRAUD_ALERT".equals(eventType)) {
                fraudAlerts.incrementAndGet();
            }
            log.info("RiskService CQRS ingested Kafka event {} for loanId={}", eventType, loanId);
        } catch (Exception ex) {
            log.warn("Failed to parse Kafka event in RiskService: {}", ex.getMessage());
        }
    }

    public PortfolioRiskSnapshot getSnapshot() {
        int approved = (int) latestStatusByLoan.values().stream().filter("APPROVED"::equals).count();
        int rejected = (int) latestStatusByLoan.values().stream().filter("REJECTED"::equals).count();
        return new PortfolioRiskSnapshot(
                totalEvents.get(),
                eventsByLoan.size(),
                fraudAlerts.get(),
                approved,
                rejected,
                List.copyOf(recent.subList(0, Math.min(8, recent.size())))
        );
    }

    public List<RiskEventItem> getEventsForLoan(String loanId) {
        return List.copyOf(eventsByLoan.getOrDefault(loanId, List.of()));
    }
}
