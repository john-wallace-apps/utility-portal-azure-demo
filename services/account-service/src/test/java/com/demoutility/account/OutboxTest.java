package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.account.requests.ServiceRequestStore;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.OutboxRelay;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The outbox (AC #3, #7; flagged: events lost or applied twice). The request and its event commit in
 * one transaction; the relay publishes after commit, keyed by account id, thin, valid against the
 * schema; SENT_TO_BILLING is recorded with the publish, once, even when the event goes twice.
 */
class OutboxTest extends AccountServiceTest {

    @Autowired
    OutboxRelay relay;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    ServiceRequestStore store;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @BeforeEach
    void clean() throws Exception {
        exec("TRUNCATE account.outbox, account.activity, account.service_request_step, account.service_request CASCADE");
        stubRead(A, "service-addresses", addressesBody("SA-0001"));
        ServiceRequestsTest.serviceable(true);
    }

    String submitMove() throws Exception {
        ResponseEntity<String> r = exchange(org.springframework.http.HttpMethod.POST, "/api/service-requests", customer(A),
                ServiceRequestsTest.move("SA-0001", ServiceRequestsTest.FUTURE), UUID.randomUUID().toString());
        return ServiceRequestsTest.JSON.readTree(r.getBody()).get("id").asText();
    }

    ResponseEntity<String> exchange(org.springframework.http.HttpMethod m, String path, String token, String body, String key) {
        var h = new org.springframework.http.HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        h.set("Idempotency-Key", key);
        return http.exchange(path, m, new org.springframework.http.HttpEntity<>(body, h), String.class);
    }

    String status(String id) {
        return jdbc.queryForObject("SELECT status FROM account.service_request WHERE id = ?", String.class, id);
    }

    int steps(String id, String step) {
        return jdbc.queryForObject("SELECT count(*) FROM account.service_request_step WHERE request_id = ? AND step = ?",
                Integer.class, id, step);
    }

    /** AC #7: one thin event per request, keyed by account id, valid against the schema; then SENT_TO_BILLING. */
    @Test
    void theRelayPublishesTheThinEventKeyedByAccountAndRecordsSentToBilling() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            String id = submitMove();
            assertThat(status(id)).isEqualTo("CHECKED");
            assertThat(relay.drain()).isEqualTo(new OutboxRelay.Drained(1, 0));
            List<ConsumerRecord<String, String>> records = poll(consumer, 1);
            assertThat(records).hasSize(1);
            ConsumerRecord<String, String> rec = records.get(0);
            assertThat(rec.key()).isEqualTo(A);
            com.demoutility.testsupport.EventSchemas.assertValid("service-request.requested.v1", rec.value());
            JsonNode e = ServiceRequestsTest.JSON.readTree(rec.value());
            assertThat(e.get("subject").asText()).isEqualTo(id);
            assertThat(e.at("/data/hasMeterAccess").asBoolean()).isFalse();
            // Thin (ADR-008): no address, phone or note anywhere in the event.
            assertThat(rec.value()).doesNotContain("Lakeview").doesNotContain("New Albany").doesNotContain("43054")
                    .doesNotContain("Elm Street");
            assertThat(status(id)).isEqualTo("SENT_TO_BILLING");
            assertThat(steps(id, "SENT_TO_BILLING")).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT request_status FROM account.activity WHERE request_id = ?", String.class, id))
                    .isEqualTo("SENT_TO_BILLING");
        }
    }

    /**
     * AC #3, the risky window (NIS-14 counsel R2): the broker ACKNOWLEDGED the send, then the transaction
     * was lost before published_at committed (a crash). The next drain re-sends the SAME event id, and the
     * request reaches SENT_TO_BILLING once with one step.
     */
    @Test
    void anAckedSendWhoseTransactionIsLostIsResentWithTheSameIdAndAppliedOnce() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            String id = submitMove();
            AtomicBoolean crash = new AtomicBoolean(true);
            OutboxRelay crashing = new OutboxRelay(jdbc, tx, kafka, Duration.ofSeconds(10), row -> {
                store.sentToBilling(id, Instant.now());
                if (crash.getAndSet(false)) {
                    throw new IllegalStateException("simulated crash after the broker ack");
                }
            });
            assertThat(crashing.drain()).isEqualTo(new OutboxRelay.Drained(0, 1));
            assertThat(status(id)).isEqualTo("CHECKED"); // the hook's change rolled back with the crash
            assertThat(relay.drain()).isEqualTo(new OutboxRelay.Drained(1, 0));
            List<ConsumerRecord<String, String>> records = poll(consumer, 2);
            assertThat(records).hasSize(2);
            Set<String> ids = new java.util.HashSet<>();
            for (var r : records) {
                ids.add(ServiceRequestsTest.JSON.readTree(r.value()).get("id").asText());
            }
            assertThat(ids).hasSize(1); // the same CloudEvents id: consumers apply it once
            assertThat(status(id)).isEqualTo("SENT_TO_BILLING");
            assertThat(steps(id, "SENT_TO_BILLING")).isEqualTo(1);
        }
    }

    /** AC #3: a broker that is down leaves the row unpublished and the request CHECKED; drain never throws. */
    @Test
    void aBrokerOutageLeavesTheEventPendingAndTheRequestChecked() throws Exception {
        String id = submitMove();
        KafkaTemplate<String, String> dead = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                "bootstrap.servers", "127.0.0.1:1", "max.block.ms", 500,
                "key.serializer", org.apache.kafka.common.serialization.StringSerializer.class,
                "value.serializer", org.apache.kafka.common.serialization.StringSerializer.class)));
        OutboxRelay deadRelay = new OutboxRelay(jdbc, tx, dead, Duration.ofSeconds(1),
                row -> store.sentToBilling(id, Instant.now()));
        assertThat(deadRelay.drain()).isEqualTo(new OutboxRelay.Drained(0, 1));
        assertThat(status(id)).isEqualTo("CHECKED");
        assertThat(relay.drain().published()).isEqualTo(1);
    }

    /** Decided stays decided (counsel R1): a late relay never moves a CONFIRMED request back. */
    @Test
    void aLateRelayNeverMovesADecidedRequestBack() throws Exception {
        String id = submitMove();
        exec("UPDATE account.service_request SET status = 'CONFIRMED' WHERE id = '" + id + "'");
        exec("UPDATE account.activity SET request_status = 'CONFIRMED' WHERE request_id = '" + id + "'");
        relay.drain();
        assertThat(status(id)).isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("SELECT request_status FROM account.activity WHERE request_id = ?", String.class, id))
                .isEqualTo("CONFIRMED");
    }

    KafkaConsumer<String, String> consumer() {
        KafkaConsumer<String, String> c = new KafkaConsumer<>(Map.of(
                "bootstrap.servers", KAFKA.getBootstrapServers(), "group.id", "outbox-test-" + UUID.randomUUID(),
                "auto.offset.reset", "latest", "key.deserializer", StringDeserializer.class,
                "value.deserializer", StringDeserializer.class));
        c.subscribe(List.of(Topics.SERVICE_REQUESTS));
        long until = System.currentTimeMillis() + 15_000;
        while (c.assignment().isEmpty() && System.currentTimeMillis() < until) {
            c.poll(Duration.ofMillis(200));
        }
        return c;
    }

    static List<ConsumerRecord<String, String>> poll(KafkaConsumer<String, String> c, int want) {
        List<ConsumerRecord<String, String>> got = new ArrayList<>();
        long until = System.currentTimeMillis() + 15_000;
        while (got.size() < want && System.currentTimeMillis() < until) {
            c.poll(Duration.ofMillis(300)).forEach(got::add);
        }
        // A little longer, so an unexpected extra record is seen too.
        c.poll(Duration.ofMillis(500)).forEach(got::add);
        return got;
    }
}
