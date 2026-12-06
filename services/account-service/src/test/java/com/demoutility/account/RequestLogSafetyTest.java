package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.OutboxRelay;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Class 4 on NIS-14's paths (counsel R7): an address or a phone a customer submits, and a payload on
 * the wire, never reach a log line or a problem this service writes. Covered: a 400 parse error, a 422,
 * a 202 and its replay, the internal response, a poison event and a failed relay send.
 */
@ExtendWith(OutputCaptureExtension.class)
class RequestLogSafetyTest extends AccountServiceTest {

    private static final String MARKER = "MARKER-7731-LAKE";
    private static final String PHONE = "(614) 555-0199";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    KafkaTemplate<String, String> kafka;

    ResponseEntity<String> submit(String key, String body) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(customer(A));
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("Idempotency-Key", key);
        return http.exchange("/api/service-requests", HttpMethod.POST, new HttpEntity<>(body, h), String.class);
    }

    @Test
    void submittedDetailsAndPayloadsNeverReachLogsOrProblems(CapturedOutput output) throws Exception {
        stubRead(A, "service-addresses", addressesBody("SA-0001"));
        ServiceRequestsTest.serviceable(true);
        String future = ServiceRequestsTest.FUTURE;
        List<ResponseEntity<String>> problems = new ArrayList<>();
        String start = """
                {"type":"START","start":{"address":{"line1":"%s","city":"New Albany","state":"OH","postalCode":"43054"},"date":"%s"},
                 "meterAccess":{"phone":"%s","notes":"%s gate"}}""".formatted(MARKER, future, PHONE, MARKER);

        // A 400: unparseable JSON that carries the marker.
        problems.add(submit(UUID.randomUUID().toString(), "{\"type\":\"START\",\"start\":{\"address\":{\"line1\":\"" + MARKER + "\" oops"));
        // A 422: a bad ZIP next to the marker, and a phone over 30 characters.
        problems.add(submit(UUID.randomUUID().toString(), start.replace("43054", MARKER).replace(PHONE, MARKER.repeat(3))));
        // A 202, its replay, and a 409.
        String key = UUID.randomUUID().toString();
        ResponseEntity<String> ok = submit(key, start);
        submit(key, start);
        problems.add(submit(key, start.replace("gate", "fence")));
        String id = ServiceRequestsTest.JSON.readTree(ok.getBody()).get("id").asText();
        // The internal response.
        apiGet("/internal/service-requests/" + id, IDP.token("account-internal", "account.internal"));
        // A failed relay send (the payload is on the outbox row).
        KafkaTemplate<String, String> dead = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                "bootstrap.servers", "127.0.0.1:1", "max.block.ms", 500,
                "key.serializer", StringSerializer.class, "value.serializer", StringSerializer.class)));
        dead.setProducerListener((org.springframework.kafka.support.ProducerListener) new com.demoutility.messaging.QuietProducerListener());
        new OutboxRelay(jdbc, tx, dead, Duration.ofSeconds(1)).drain();
        // A poison event carrying the marker, and one with a mismatched account: both dead-lettered.
        try (var dlt = ConsumersTest.deadLetters(Topics.SERVICE_REQUEST_RESULTS)) {
            kafka.send(Topics.SERVICE_REQUEST_RESULTS, A, "{\"id\":\"x\",\"data\":{\"line1\":\"" + MARKER + "\"} broken").get();
            kafka.send(Topics.SERVICE_REQUEST_RESULTS, A, ConsumersTest.confirmed(UUID.randomUUID().toString(), id, A, B,
                    ",\"line1\":\"" + MARKER + "\"")).get();
            assertThat(OutboxTest.poll(dlt, 2)).hasSize(2);
        }

        assertThat(ok.getStatusCode().value()).isEqualTo(202);
        assertThat(problems).extracting(r -> r.getStatusCode().value()).containsExactly(400, 422, 409);
        for (ResponseEntity<String> r : problems) {
            assertThat(r.getBody()).doesNotContain(MARKER).doesNotContain(PHONE);
        }
        assertThat(output.getAll()).doesNotContain(MARKER).doesNotContain(PHONE).doesNotContain("Lakeview");
    }
}
