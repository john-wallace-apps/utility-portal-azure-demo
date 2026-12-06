package com.demoutility.account.messaging;

import com.demoutility.account.requests.ServiceRequestStore;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.DeadLetters;
import com.demoutility.messaging.OutboxRelay;
import com.demoutility.messaging.QuietProducerListener;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The Account Service's Kafka wiring, from the shared messaging module: the outbox relay with the
 * SENT_TO_BILLING hook, the quiet producer listener (no key or payload in logs) and the dead-letter error
 * handler every listener uses (3 attempts, then {@code <topic>.dlt}).
 */
@Configuration
@EnableScheduling
public class MessagingConfig {

    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    QuietProducerListener kafkaProducerListener() {
        return new QuietProducerListener();
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template) {
        return DeadLetters.errorHandler(template);
    }

    /**
     * Each published service-request event moves its request to SENT_TO_BILLING in the publish's own
     * transaction. The request id is the event's subject. Idempotent (only from CHECKED), as a hook must be.
     */
    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka,
            ServiceRequestStore store, ObjectMapper json, Clock clock,
            @Value("${demo.outbox.send-timeout}") Duration sendTimeout) {
        return new OutboxRelay(jdbc, tx, kafka, sendTimeout, row -> {
            if (Topics.SERVICE_REQUESTS.equals(row.topic())) {
                store.sentToBilling(OutboxDrain.subject(json, row), clock.instant());
            }
        });
    }
}
