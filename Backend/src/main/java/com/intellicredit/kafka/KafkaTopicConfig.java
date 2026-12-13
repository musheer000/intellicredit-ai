package com.intellicredit.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Value("${app.kafka.topic-partitions:2}")
    private int topicPartitions;

    @Bean
    public NewTopic loanEventsTopic(@Value("${app.kafka.topics.loan-events}") String topic) {
        return TopicBuilder.name(topic).partitions(topicPartitions).replicas(1).build();
    }

    @Bean
    public NewTopic documentVerificationTopic(@Value("${app.kafka.topics.document-verification}") String topic) {
        return TopicBuilder.name(topic).partitions(topicPartitions).replicas(1).build();
    }

    @Bean
    public NewTopic notificationsTopic(@Value("${app.kafka.topics.notifications}") String topic) {
        return TopicBuilder.name(topic).partitions(topicPartitions).replicas(1).build();
    }
}
