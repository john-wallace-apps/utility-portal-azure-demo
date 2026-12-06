package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.demoutility.contracts.events.EventIds;
import com.demoutility.contracts.events.Topics;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * The two consumers (AC #4, #8; flagged: processed_event). Events go through the real broker into the
 * running service. Each event is applied once; a decided request stays decided; an event that must never
 * be applied (an account mismatch, another account's request, an unknown request) ends on the
 * dead-letter topic after 3 attempts and changes nothing.
 */
class ConsumersTest extends AccountServiceTest {

    static final String REQUEST = "SR-20001";
    static final String DETAILS = """
            {"type":"MOVE","stop":{"serviceAddressId":"SA-0001","date":"2026-12-19",
              "address":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"}},
             "start":{"address":{"line1":"118 Lakeview Drive","city":"New Albany","state":"OH","postalCode":"43054"},
              "date":"2026-12-19"},"notifyEmail":true}""";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @BeforeEach
    void seedOneSentRequest() throws Exception {
        exec("TRUNCATE account.outbox, account.activity, account.service_request_step, account.service_request, "
                + "account.processed_event CASCADE");
        exec("""
                INSERT INTO account.service_request (id, account_id, type, status, payload, correlation_id, idempotency_key)
                VALUES ('%s', '%s', 'MOVE', 'SENT_TO_BILLING', '%s', '%s', 'k-%s');
                INSERT INTO account.service_request_step (request_id, step, at) VALUES
                  ('%s', 'SUBMITTED', now()), ('%s', 'CHECKED', now()), ('%s', 'SENT_TO_BILLING', now());
                INSERT INTO account.activity (account_id, kind, request_id, request_type, request_status, occurred_at)
                VALUES ('%s', 'REQUEST', '%s', 'MOVE', 'SENT_TO_BILLING', now());"""
                .formatted(REQUEST, A, DETAILS, "0".repeat(32), UUID.randomUUID(), REQUEST, REQUEST, REQUEST, A, REQUEST));
    }

    static String confirmed(String id, String requestId, String envelopeAccount, String dataAccount) {
        return confirmed(id, requestId, envelopeAccount, dataAccount, ",\"aFieldFromTheFuture\":{\"x\":1}");
    }

    static String confirmed(String id, String requestId, String envelopeAccount, String dataAccount, String extra) {
        return """
                {"specversion":"1.0","id":"%s","source":"/mock-cis","type":"com.demoutility.service-request.confirmed.v1",
                 "subject":"%s","time":"2026-12-04T14:16:40Z","datacontenttype":"application/json",
                 "traceparent":"00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01","accountid":"%s",
                 "data":{"requestId":"%s","accountId":"%s","type":"MOVE","notifyEmail":true,
                         "confirmedAt":"2026-12-04T14:16:40Z","confirmedBy":"AUTO","cisOrderNumber":"CIS-1001"%s}}"""
                .formatted(id, requestId, envelopeAccount, requestId, dataAccount, extra);
    }

    static String rejected(String id, String requestId) {
        return """
                {"specversion":"1.0","id":"%s","source":"/mock-cis","type":"com.demoutility.service-request.rejected.v1",
                 "subject":"%s","time":"2026-12-04T14:20:00Z","datacontenttype":"application/json",
                 "traceparent":"00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01","accountid":"%s",
                 "data":{"requestId":"%s","accountId":"%s","type":"MOVE","notifyEmail":true,"rejectedAt":"2026-12-04T14:20:00Z",
                         "reasonCode":"ADDRESS_NOT_SERVICEABLE","reasonText":"We don't provide gas service at that address."}}"""
                .formatted(id, requestId, A, requestId, A);
    }

    static String posted(String paymentId, String account) {
        return """
                {"specversion":"1.0","id":"%s","source":"/payment-processor","type":"com.demoutility.payment.posted.v1",
                 "subject":"%s","time":"2026-12-05T07:06:41Z","datacontenttype":"application/json",
                 "traceparent":"00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01","accountid":"%s",
                 "data":{"paymentId":"%s","accountId":"%s","amount":"42.10","currency":"USD","paidOn":"2026-12-04",
                         "method":"BANK_BILL_PAY","fileName":"PAY-20261205.csv","runId":"%s","postedAt":"2026-12-05T07:06:41Z"}}"""
                .formatted(EventIds.paymentPosted(paymentId), paymentId, account, paymentId, account, UUID.randomUUID());
    }

    void send(String topic, String key, String value) throws Exception {
        kafka.send(topic, key, value).get();
    }

    String status() {
        return jdbc.queryForObject("SELECT status FROM account.service_request WHERE id = ?", String.class, REQUEST);
    }

    int processed() {
        return jdbc.queryForObject("SELECT count(*) FROM account.processed_event", Integer.class);
    }

    /** AC #4, #8: CONFIRMED with its step and feed row; an unknown field is ignored (tolerant reader). */
    @Test
    void aConfirmationIsAppliedWithItsStepAndFeedRow() throws Exception {
        String id = EventIds.requestConfirmed(REQUEST);
        com.demoutility.testsupport.EventSchemas.assertValid("service-request.confirmed.v1", confirmed(id, REQUEST, A, A, ""));
        send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, REQUEST, A, A));
        await().atMost(Duration.ofSeconds(20)).until(() -> status().equals("CONFIRMED"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account.service_request_step WHERE request_id = ? AND step = 'CONFIRMED'",
                Integer.class, REQUEST)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT request_status FROM account.activity WHERE request_id = ?", String.class, REQUEST))
                .isEqualTo("CONFIRMED");
        ResponseView view = new ResponseView(apiGet("/api/service-requests/" + REQUEST, customer(A)).getBody());
        assertThat(view.body()).contains("\"step\":\"CONFIRMED\"");
    }

    /** AC #4: the same event delivered twice changes the status once (one processed_event row, one step). */
    @Test
    void theSameResultDeliveredTwiceIsAppliedOnce() throws Exception {
        String id = EventIds.requestConfirmed(REQUEST);
        send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, REQUEST, A, A));
        send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, REQUEST, A, A));
        send(Topics.PAYMENTS, A, posted("BANK-1", A)); // a marker behind both, on another topic
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 2);
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> processed() == 2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account.processed_event WHERE event_id = ?::uuid",
                Integer.class, id)).isEqualTo(1);
        assertThat(status()).isEqualTo("CONFIRMED");
    }

    /**
     * processed_event alone (the effects are also idempotent, so a plain duplicate cannot prove it): an
     * event already recorded for this consumer is skipped, even though applying it would change the request.
     */
    @Test
    void anEventAlreadyRecordedAsProcessedIsSkipped() throws Exception {
        String id = EventIds.requestConfirmed(REQUEST);
        exec("INSERT INTO account.processed_event (consumer, event_id) VALUES ('account-service.service-request-results', '" + id + "')");
        send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, REQUEST, A, A));
        send(Topics.SERVICE_REQUEST_RESULTS, A, rejected(EventIds.requestRejected(REQUEST), REQUEST)); // a marker behind it
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 2);
        assertThat(status()).isEqualTo("REJECTED"); // the marker applied; the recorded confirmation never did
    }

    /** events.md: the consumer group is named after the service, not after a listener id (found driving NIS-14). */
    @Test
    void bothListenersJoinTheServicesGroup() throws Exception {
        send(Topics.PAYMENTS, A, posted("BANK-G-1", A));
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 1);
        java.util.Properties p = new java.util.Properties();
        p.put("bootstrap.servers", KAFKA.getBootstrapServers());
        try (var admin = org.apache.kafka.clients.admin.AdminClient.create(p)) {
            var groups = admin.listConsumerGroups().all().get().stream()
                    .map(org.apache.kafka.clients.admin.ConsumerGroupListing::groupId).toList();
            assertThat(groups).contains("account-service").noneMatch(g -> g.startsWith("account-service."));
        }
    }

    /** Decided stays decided (counsel R1): a REJECTED with another id after CONFIRMED changes nothing. */
    @Test
    void aLaterRejectionNeverFlipsAConfirmedRequest() throws Exception {
        send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(EventIds.requestConfirmed(REQUEST), REQUEST, A, A));
        await().atMost(Duration.ofSeconds(20)).until(() -> status().equals("CONFIRMED"));
        send(Topics.SERVICE_REQUEST_RESULTS, A, rejected(EventIds.requestRejected(REQUEST), REQUEST));
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 2);
        assertThat(status()).isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("SELECT request_status FROM account.activity WHERE request_id = ?", String.class, REQUEST))
                .isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account.service_request_step WHERE request_id = ? AND step = 'REJECTED'",
                Integer.class, REQUEST)).isZero();
    }

    /** A rejection stores the CANNED text for its code, shown on the Status timeline. */
    @Test
    void aRejectionStoresTheCannedReason() throws Exception {
        send(Topics.SERVICE_REQUEST_RESULTS, A, rejected(EventIds.requestRejected(REQUEST), REQUEST));
        await().atMost(Duration.ofSeconds(20)).until(() -> status().equals("REJECTED"));
        String body = apiGet("/api/service-requests/" + REQUEST, customer(A)).getBody();
        API.assertConforms("GET", "/service-requests/{id}", 200, body);
        assertThat(body).contains("\"reasonCode\":\"ADDRESS_NOT_SERVICEABLE\"")
                .contains("We don't provide gas service at that address.");
    }

    /** Never applied, dead-lettered: the envelope names one account and the data another. */
    @Test
    void anAccountMismatchGoesToTheDeadLetterTopicAndChangesNothing() throws Exception {
        try (KafkaConsumer<String, String> dlt = deadLetters(Topics.SERVICE_REQUEST_RESULTS)) {
            String id = UUID.randomUUID().toString();
            send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, REQUEST, A, B));
            assertThat(OutboxTest.poll(dlt, 1)).extracting(ConsumerRecord::value).anyMatch(v -> v.contains(id));
            assertThat(status()).isEqualTo("SENT_TO_BILLING");
            assertThat(processed()).isZero();
        }
    }

    /** Class 2: a result naming another account (envelope and data agree) never touches this account's request. */
    @Test
    void aResultForAnotherAccountsRequestIsDeadLettered() throws Exception {
        try (KafkaConsumer<String, String> dlt = deadLetters(Topics.SERVICE_REQUEST_RESULTS)) {
            String id = UUID.randomUUID().toString();
            send(Topics.SERVICE_REQUEST_RESULTS, B, confirmed(id, REQUEST, B, B));
            assertThat(OutboxTest.poll(dlt, 1)).extracting(ConsumerRecord::value).anyMatch(v -> v.contains(id));
            assertThat(status()).isEqualTo("SENT_TO_BILLING");
            assertThat(processed()).isZero();
        }
    }

    @Test
    void aResultForAnUnknownRequestIsDeadLettered() throws Exception {
        try (KafkaConsumer<String, String> dlt = deadLetters(Topics.SERVICE_REQUEST_RESULTS)) {
            String id = UUID.randomUUID().toString();
            send(Topics.SERVICE_REQUEST_RESULTS, A, confirmed(id, "SR-99999", A, A));
            assertThat(OutboxTest.poll(dlt, 1)).extracting(ConsumerRecord::value).anyMatch(v -> v.contains(id));
        }
    }

    /** A payment adds one PAYMENT feed row; delivered twice, still one. The feed answers newest first. */
    @Test
    void aPaymentAddsOneFeedRowEvenWhenDeliveredTwice() throws Exception {
        send(Topics.PAYMENTS, A, posted("BANK-20261205-000001", A));
        send(Topics.PAYMENTS, A, posted("BANK-20261205-000001", A));
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 1);
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> processed() == 1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account.activity WHERE payment_id = 'BANK-20261205-000001'",
                Integer.class)).isEqualTo(1);
        String feed = apiGet("/api/account/activity", customer(A)).getBody();
        API.assertConforms("GET", "/account/activity", 200, feed);
        // Newest first: the seeded request row (now) before the payment (posted Dec 5, 07:06 UTC).
        assertThat(ServiceRequestsTest.JSON.readTree(feed).findValuesAsText("kind")).containsExactly("REQUEST", "PAYMENT");
        assertThat(feed).contains("\"amount\":\"42.10\"");
        assertThat(apiGet("/api/account/activity", customer(B)).getBody()).isEqualTo("[]");
    }

    @Test
    void theFeedHonoursItsLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            send(Topics.PAYMENTS, A, posted("BANK-L-" + i, A));
        }
        await().atMost(Duration.ofSeconds(20)).until(() -> processed() == 3);
        assertThat(ServiceRequestsTest.JSON.readTree(apiGet("/api/account/activity?limit=2", customer(A)).getBody()).size())
                .isEqualTo(2);
        assertThat(apiGet("/api/account/activity?limit=51", customer(A)).getStatusCode().value()).isEqualTo(400);
        assertThat(apiGet("/api/account/activity?limit=0", customer(A)).getStatusCode().value()).isEqualTo(400);
    }

    static KafkaConsumer<String, String> deadLetters(String topic) {
        KafkaConsumer<String, String> c = new KafkaConsumer<>(Map.of(
                "bootstrap.servers", KAFKA.getBootstrapServers(), "group.id", "dlt-test-" + UUID.randomUUID(),
                "auto.offset.reset", "latest", "key.deserializer", StringDeserializer.class,
                "value.deserializer", StringDeserializer.class));
        c.subscribe(List.of(Topics.deadLetter(topic)));
        long until = System.currentTimeMillis() + 15_000;
        while (c.assignment().isEmpty() && System.currentTimeMillis() < until) {
            c.poll(Duration.ofMillis(200));
        }
        return c;
    }

    record ResponseView(String body) {}
}
