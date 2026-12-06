package com.demoutility.cis.messaging;

import com.demoutility.cis.requests.LookupUnavailable;
import com.demoutility.messaging.DeadLetters;
import com.demoutility.messaging.OutboxRelay;
import com.demoutility.messaging.QuietProducerListener;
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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The Mock CIS's Kafka wiring, from the shared messaging module (the shape of account-service's): the outbox
 * relay that publishes the results, the quiet producer listener (no key or payload in logs) and the
 * dead-letter error handler, which retries a lookup that is down instead of dead-lettering it.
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
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template,
            @Value("${demo.lookup-retry-ms}") long[] retryMs) {
        return DeadLetters.errorHandler(template, LookupUnavailable.class, retryMs);
    }

    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka,
            @Value("${demo.outbox.send-timeout}") Duration sendTimeout) {
        return new OutboxRelay(jdbc, tx, kafka, sendTimeout);
    }

    /** Drains the outbox on a fixed delay (OUTBOX_POLL_MS); drain() never throws, so a broker outage only waits. */
    @Component
    static class OutboxDrain {
        private final OutboxRelay relay;

        OutboxDrain(OutboxRelay relay) {
            this.relay = relay;
        }

        @Scheduled(fixedDelayString = "${demo.outbox.poll-ms}")
        void drain() {
            relay.drain();
        }
    }
}
