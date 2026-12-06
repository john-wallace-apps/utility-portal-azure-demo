package com.demoutility.cis;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.OutboxRelay;
import com.demoutility.testsupport.ContractOracle;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Autowired;

/** Helpers for the work-queue tests: publish requested events, stub the lookup, read the outbox and the DLT. */
abstract class WorkQueueTestBase extends MockCisTest {

    protected static final String A = "0000-1234-56";
    protected static final String B = "0000-7777-01";
    protected static final ContractOracle INTERNAL = ContractOracle.of("account-internal.openapi.yaml");
    private static final KafkaProducer<String, String> PRODUCER;

    static {
        Properties p = new Properties();
        p.put("bootstrap.servers", KAFKA.getBootstrapServers());
        p.put("key.serializer", StringSerializer.class.getName());
        p.put("value.serializer", StringSerializer.class.getName());
        PRODUCER = new KafkaProducer<>(p);
    }

    @Autowired
    protected OutboxRelay relay;

    /** A request id no other test uses. */
    protected static String newRequestId() {
        return "SR-" + ThreadLocalRandom.current().nextInt(20000, 99999999);
    }

    protected static String ops() {
        return IDP.token(USER, "ops-admin");
    }

    /** A MOVE requested event, as the Account Service's relay publishes it. */
    protected static String requested(String eventId, String envelopeAccount, String dataAccount, String requestId,
            boolean notifyEmail) {
        return """
                {"specversion":"1.0","id":"%s","source":"/account-service","type":"%s","subject":"%s",
                 "time":"2026-12-06T14:00:00Z","datacontenttype":"application/json",
                 "traceparent":"00-7f3a9c210b6e4d2a9c5b1e8f3a7d6c40-b7ad6b7169203331-01","accountid":"%s",
                 "data":{"requestId":"%s","accountId":"%s","type":"MOVE","submittedAt":"2026-12-06T13:59:58Z",
                  "notifyEmail":%s,"stop":{"serviceAddressId":"SA-0001","date":"2026-12-19"},"start":{"date":"2026-12-19"},
                  "futureField":"ignored"}}"""
                .formatted(eventId, EventTypes.SERVICE_REQUEST_REQUESTED, requestId, envelopeAccount, requestId,
                        dataAccount, notifyEmail);
    }

    protected static String requested(String requestId, String account) {
        return requested(UUID.randomUUID().toString(), account, account, requestId, true);
    }

    protected static void publish(String account, String value) {
        try {
            PRODUCER.send(new ProducerRecord<>(Topics.SERVICE_REQUESTS, account, value)).get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The lookup's 200 for a request, checked against account-internal.openapi.yaml. No notifyEmail in details. */
    protected static String lookupBody(String requestId, String account, String line1) {
        String body = """
                {"requestId":"%s","accountId":"%s","details":{"type":"MOVE",
                 "stop":{"serviceAddressId":"SA-0001","date":"2026-12-19",
                  "address":{"line1":"%s","city":"Columbus","state":"OH","postalCode":"43215"}},
                 "start":{"address":{"line1":"118 Lakeview Drive","city":"New Albany","state":"OH","postalCode":"43054"},
                  "date":"2026-12-19"}}}""".formatted(requestId, account, line1);
        INTERNAL.assertConforms("GET", "/service-requests/{requestId}", 200, body);
        return body;
    }

    protected static void stubLookup(String requestId, ResponseDefinitionBuilder response) {
        ACCOUNT.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo("/internal/service-requests/" + requestId)).willReturn(response));
    }

    protected static void stubFound(String requestId, String account) {
        stubLookup(requestId, json(200, lookupBody(requestId, account, "42 Elm Street")));
    }

    protected static ResponseDefinitionBuilder json(int status, String body) {
        return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body);
    }

    /** account-service's own 404 for an unknown request (ServiceRequestController). */
    protected static ResponseDefinitionBuilder ownNotFound() {
        return aResponse().withStatus(404).withHeader("Content-Type", "application/problem+json").withBody(
                "{\"type\":\"https://demoutility.example/problems/not-found\",\"title\":\"Not found\",\"status\":404,"
                        + "\"detail\":\"There is no such request.\"}");
    }

    protected static int lookups(String requestId) {
        return ACCOUNT.findAll(com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor(
                urlPathEqualTo("/internal/service-requests/" + requestId))).size();
    }

    protected static void await(String what, Duration within, BooleanSupplier done) {
        Instant end = Instant.now().plus(within);
        while (!done.getAsBoolean()) {
            if (Instant.now().isAfter(end)) {
                throw new AssertionError("timed out waiting for " + what);
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    protected static String item(String requestId, String column) {
        try {
            return sql("SELECT " + column + " FROM work_item WHERE request_id = '" + requestId + "'");
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static void awaitItem(String requestId) {
        await("work item " + requestId, Duration.ofSeconds(20), () -> item(requestId, "status") != null);
    }

    /** A PENDING item put straight into the table (for decision tests that need no consumer). */
    protected static void pending(String requestId, String account) throws java.sql.SQLException {
        exec("""
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at)
                VALUES ('%s', '%s', 'MOVE', '{"type":"MOVE","notifyEmail":false,
                  "stop":{"serviceAddressId":"SA-0001","date":"2026-12-19",
                   "address":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"}},
                  "start":{"address":{"line1":"118 Lakeview Drive","city":"New Albany","state":"OH","postalCode":"43054"},
                   "date":"2026-12-19"},
                  "traceparent":"00-11111111111111111111111111111111-2222222222222222-01"}',
                  now() - interval '1 minute', 'PENDING', now() - interval '1 minute')""".formatted(requestId, account));
    }

    protected static int outboxRows(String requestId) {
        try {
            return Integer.parseInt(sql("SELECT count(*) FROM outbox WHERE payload->>'subject' = '" + requestId + "'"));
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static String outboxPayload(String requestId) {
        try {
            return sql("SELECT payload::text FROM outbox WHERE payload->>'subject' = '" + requestId + "'");
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Every record now on a topic whose value mentions the text (read from the start, never committed). */
    protected static List<ConsumerRecord<String, String>> records(String topic, String containing) {
        Properties p = new Properties();
        p.put("bootstrap.servers", KAFKA.getBootstrapServers());
        p.put("key.deserializer", StringDeserializer.class.getName());
        p.put("value.deserializer", StringDeserializer.class.getName());
        p.put("enable.auto.commit", "false");
        List<ConsumerRecord<String, String>> out = new ArrayList<>();
        try (KafkaConsumer<String, String> c = new KafkaConsumer<>(p)) {
            List<TopicPartition> parts = new ArrayList<>();
            for (int i = 0; i < Topics.PARTITIONS; i++) {
                parts.add(new TopicPartition(topic, i));
            }
            c.assign(parts);
            c.seekToBeginning(parts);
            var end = c.endOffsets(parts);
            Instant stop = Instant.now().plusSeconds(10);
            while (parts.stream().anyMatch(tp -> c.position(tp) < end.get(tp)) && Instant.now().isBefore(stop)) {
                for (ConsumerRecord<String, String> r : c.poll(Duration.ofMillis(200))) {
                    if (r.value() != null && r.value().contains(containing)) {
                        out.add(r);
                    }
                }
            }
        }
        return out;
    }

    protected static void assertNoDeadLetter(String requestId) {
        assertThat(records(Topics.deadLetter(Topics.SERVICE_REQUESTS), requestId)).as("dead letters for " + requestId).isEmpty();
    }
}
