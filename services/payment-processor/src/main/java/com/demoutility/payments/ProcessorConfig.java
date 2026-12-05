package com.demoutility.payments;

import com.demoutility.payments.cis.CisPaymentsClient;
import com.demoutility.payments.cis.ClientCredentialsTokens;
import com.demoutility.payments.cis.TokenSupplier;
import com.demoutility.payments.outbox.OutboxRelay;
import com.demoutility.payments.run.PaymentRunService;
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
    @ConditionalOnMissingBean
    TokenSupplier cisTokens(@Value("${payments.cis.token-uri}") String tokenUri,
            @Value("${payments.cis.client-id}") String clientId,
            @Value("${payments.cis.client-secret}") String secret,
            @Value("${payments.cis.token-scope:}") String scope,
            @Value("${payments.cis.timeout}") Duration timeout, Clock clock) {
        return new ClientCredentialsTokens(http(timeout).build(), tokenUri, clientId, secret, scope, clock);
    }

    @Bean
    CisPaymentsClient cisPaymentsClient(@Value("${payments.cis.base-url}") String baseUrl,
            @Value("${payments.cis.timeout}") Duration timeout,
            @Value("${payments.cis.attempts}") int attempts,
            @Value("${payments.cis.backoff}") Duration backoff, TokenSupplier tokens) {
        return new CisPaymentsClient(http(timeout).baseUrl(baseUrl).build(), tokens, attempts, backoff);
    }

    @Bean
    PaymentRunService paymentRunService(JdbcTemplate jdbc, TransactionTemplate tx, CisPaymentsClient cis, Clock clock,
            @Value("${payments.chunk-size}") int chunkSize) {
        return new PaymentRunService(jdbc, tx, cis, clock, chunkSize);
    }

    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka,
            @Value("${payments.outbox.send-timeout}") Duration sendTimeout) {
        return new OutboxRelay(jdbc, tx, kafka, sendTimeout);
    }
}
