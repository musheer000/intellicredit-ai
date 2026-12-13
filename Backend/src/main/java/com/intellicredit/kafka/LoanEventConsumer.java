package com.intellicredit.kafka;

import com.intellicredit.domain.AuditLog;
import com.intellicredit.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class LoanEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(LoanEventConsumer.class);

    private final AuditLogRepository auditLogRepository;
    private final LiveEventBroadcaster broadcaster;

    public LoanEventConsumer(AuditLogRepository auditLogRepository, LiveEventBroadcaster broadcaster) {
        this.auditLogRepository = auditLogRepository;
        this.broadcaster = broadcaster;
    }

    @KafkaListener(topics = "${app.kafka.topics.loan-events}", groupId = "intellicredit-group")
    public void handleLoanEvent(LoanEvent event) {
        log.info("Consumed loan event: loanId={}, type={}, status={}", event.loanId(), event.eventType(), event.status());
        broadcaster.broadcast(event);
    }

    @KafkaListener(topics = "${app.kafka.topics.document-verification}", groupId = "intellicredit-group")
    public void handleDocumentVerification(LoanEvent event) {
        log.info("Running async document verification for loanId={}", event.loanId());
        auditLogRepository.save(new AuditLog(
                event.loanId(),
                "system-kafka-worker",
                "DOCUMENT_VERIFICATION_PROCESSED",
                event.message()
        ));
        broadcaster.broadcast(event);
    }

    @KafkaListener(topics = "${app.kafka.topics.notifications}", groupId = "intellicredit-group")
    public void handleNotification(LoanEvent event) {
        log.info("Dispatched notification to applicant for loanId={}: {}", event.loanId(), event.message());
        broadcaster.broadcast(event);
    }
}
