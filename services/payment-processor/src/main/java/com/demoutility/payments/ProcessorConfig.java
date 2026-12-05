package com.demoutility.payments;

import com.demoutility.payments.cis.CisPaymentsClient;
import com.demoutility.payments.outbox.OutboxRelay;
import com.demoutility.payments.run.PaymentRunService;
import com.demoutility.security.ServiceTokens;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/** Every endpoint, credential and switch comes from environment configuration (application.yml). */
@Configuration
public class ProcessorConfig {

    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }

    private static RestClient.Builder http(Duration timeout) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    CisPaymentsClient cisPaymentsClient(@Value("${payments.cis.base-url}") String baseUrl,
            @Value("${payments.cis.token-uri}") String tokenUri,
            @Value("${payments.cis.client-id}") String clientId,
            @Value("${payments.cis.client-secret}") String secret,
            @Value("${payments.cis.token-scope:}") String scope,
            @Value("${payments.cis.timeout}") Duration timeout,
            @Value("${payments.cis.attempts}") int attempts,
            @Value("${payments.cis.backoff}") Duration backoff) {
        return new CisPaymentsClient(CisPaymentsClient.json(http(timeout)).baseUrl(baseUrl)
                .requestInterceptor(ServiceTokens.clientCredentials(tokenUri, clientId, secret, scope, timeout)).build(),
                attempts, backoff);
    }

    @Bean
    PaymentRunService paymentRunService(JdbcTemplate jdbc, TransactionTemplate tx, CisPaymentsClient cis, Clock clock,
            @Value("${payments.chunk-size}") int chunkSize) {
        return new PaymentRunService(jdbc, tx, cis, clock, chunkSize);
    }

    /** Spring Kafka's default listener logs the record key (an account id) and payload on a failure. */
    @Bean
    org.springframework.kafka.support.ProducerListener<Object, Object> kafkaProducerListener() {
        return new org.springframework.kafka.support.ProducerListener<>() {
            @Override
            public void onError(org.apache.kafka.clients.producer.ProducerRecord<Object, Object> record,
                    org.apache.kafka.clients.producer.RecordMetadata metadata, Exception e) {
                org.slf4j.LoggerFactory.getLogger(OutboxRelay.class)
                        .warn("send to {} failed ({})", record.topic(), e.getClass().getSimpleName());
            }
        };
    }

    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka,
            @Value("${payments.outbox.send-timeout}") Duration sendTimeout) {
        return new OutboxRelay(jdbc, tx, kafka, sendTimeout);
    }
}
