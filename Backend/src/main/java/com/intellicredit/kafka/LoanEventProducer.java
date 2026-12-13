package com.intellicredit.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class LoanEventProducer {

    private static final Logger log = LoggerFactory.getLogger(LoanEventProducer.class);

    private final KafkaTemplate<String, LoanEvent> kafkaTemplate;
    private final String loanEventsTopic;
    private final String documentVerificationTopic;
    private final String notificationsTopic;

    public LoanEventProducer(
            KafkaTemplate<String, LoanEvent> kafkaTemplate,
            @Value("${app.kafka.topics.loan-events}") String loanEventsTopic,
            @Value("${app.kafka.topics.document-verification}") String documentVerificationTopic,
            @Value("${app.kafka.topics.notifications}") String notificationsTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.loanEventsTopic = loanEventsTopic;
        this.documentVerificationTopic = documentVerificationTopic;
        this.notificationsTopic = notificationsTopic;
    }

    public void publishLoanEvent(LoanEvent event) {
        log.info("Publishing loan event {} for loanId={}", event.eventType(), event.loanId());
        kafkaTemplate.send(loanEventsTopic, String.valueOf(event.loanId()), event);
    }

    public void publishDocumentVerification(LoanEvent event) {
        log.info("Publishing document verification event for loanId={}", event.loanId());
        kafkaTemplate.send(documentVerificationTopic, String.valueOf(event.loanId()), event);
    }

    public void publishNotification(LoanEvent event) {
        log.info("Publishing notification event for loanId={}", event.loanId());
        kafkaTemplate.send(notificationsTopic, String.valueOf(event.loanId()), event);
    }
}
