package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.Topics;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Class 4 on the work-queue path (NIS-17 counsel, Risk F1 and Security #2): the lookup's answer (addresses),
 * a stored payload, and the clerk's words reach no log line, no dead-letter header and no error response,
 * whatever fails. Each guard is proven by deleting it (the card records the runs).
 */
@ExtendWith(OutputCaptureExtension.class)
class WorkQueueLogSafetyTest extends WorkQueueTestBase {

    private static final String MARKER = "MARKER-3318-OAK";
    private static final String DLT = Topics.deadLetter(Topics.SERVICE_REQUESTS);

    @Autowired
    JdbcTemplate jdbc;

    private static void assertNoMarkerInHeaders(String requestId) {
        for (ConsumerRecord<String, String> r : records(DLT, requestId)) {
            assertThat(r.value()).doesNotContain(MARKER);
            for (Header h : r.headers()) {
                assertThat(new String(h.value(), StandardCharsets.UTF_8)).as(h.key()).doesNotContain(MARKER);
            }
        }
    }

    /** Another account's answer, holding an address: dead-lettered, and the address is nowhere. */
    @Test
    void aMismatchedLookupAnswerIsNeverLogged(CapturedOutput output) {
        String id = newRequestId();
        stubLookup(id, json(200, lookupBody(id, B, MARKER + " Street")));
        publish(A, requested(id, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        assertNoMarkerInHeaders(id);
        assertThat(output.getAll()).doesNotContain(MARKER);
    }

    @Test
    void errorBodiesFromTheLookupAreNeverLogged(CapturedOutput output) {
        String down = newRequestId();
        stubLookup(down, json(500, "{\"detail\":\"" + MARKER + "\"}"));
        publish(A, requested(down, A));
        await("three lookups", Duration.ofSeconds(15), () -> lookups(down) >= 3);
        stubFound(down, A);
        awaitItem(down);

        String unknown = newRequestId();
        stubLookup(unknown, ownNotFound().withBody("{\"type\":\"https://demoutility.example/problems/not-found\","
                + "\"title\":\"Not found\",\"status\":404,\"detail\":\"" + MARKER + "\"}"));
        publish(A, requested(unknown, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, unknown).isEmpty());
        assertNoMarkerInHeaders(unknown);

        String garbled = newRequestId();
        stubLookup(garbled, json(200, "{\"accountId\":\"" + A + "\",\"details\":{\"x\":\"" + MARKER + "\"")); // cut off
        publish(A, requested(garbled, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, garbled).isEmpty());
        assertNoMarkerInHeaders(garbled);

        assertThat(output.getAll()).doesNotContain(MARKER);
    }

    /**
     * A database refusal of a payload holding an address: the Postgres driver quotes the failing row ("Failing
     * row contains (...)") unless logServerErrorDetail is off. A test-only constraint makes the insert fail on
     * the marker, once through the consumer (DLT headers and logs) and once straight through the app's own
     * datasource, whose exception message must name the constraint and never the row.
     */
    @Test
    void aRefusedInsertNeverQuotesTheRow(CapturedOutput output) throws Exception {
        String id = newRequestId();
        exec("ALTER TABLE work_item ADD CONSTRAINT test_refuse_marker CHECK (payload::text NOT LIKE '%" + MARKER + "%')");
        try {
            stubLookup(id, json(200, lookupBody(id, A, MARKER + " Street")));
            publish(A, requested(id, A));
            await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
            try {
                jdbc.update("INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at) "
                        + "VALUES (?, ?, 'MOVE', ?::jsonb, now(), 'PENDING', now())",
                        newRequestId(), A, "{\"line1\":\"" + MARKER + "\"}");
                throw new AssertionError("the test constraint did not refuse the row");
            } catch (DataAccessException e) {
                assertThat(e.getMostSpecificCause().getMessage()).contains("test_refuse_marker").doesNotContain(MARKER);
                assertThat(e.getMessage()).doesNotContain(MARKER);
            }
        } finally {
            exec("ALTER TABLE work_item DROP CONSTRAINT test_refuse_marker");
        }
        assertNoMarkerInHeaders(id);
        assertThat(output.getAll()).doesNotContain(MARKER);
    }

    @Test
    void theClerksTextIsNeverLoggedOrEchoed(CapturedOutput output) throws Exception {
        String id = newRequestId();
        pending(id, A);
        ResponseEntity<String> tooLong = post("/api/ops/work-queue/" + id + "/reject", ops(),
                "{\"reasonCode\":\"OTHER\",\"reasonText\":\"" + MARKER + "x".repeat(500) + "\"}");
        assertThat(tooLong.getStatusCode().value()).isEqualTo(422);
        assertThat(tooLong.getBody()).doesNotContain(MARKER);
        ResponseEntity<String> badCode = post("/api/ops/work-queue/" + id + "/reject", ops(),
                "{\"reasonCode\":\"" + MARKER + "\",\"reasonText\":\"" + MARKER + "\"}");
        assertThat(badCode.getStatusCode().value()).isEqualTo(422);
        assertThat(badCode.getBody()).doesNotContain(MARKER);
        ResponseEntity<String> ok = post("/api/ops/work-queue/" + id + "/reject", ops(),
                "{\"reasonCode\":\"OTHER\",\"reasonText\":\"" + MARKER + "\"}");
        assertThat(ok.getStatusCode().value()).isEqualTo(200);
        assertThat(outboxPayload(id)).doesNotContain(MARKER);
        relay.drain();
        assertThat(output.getAll()).doesNotContain(MARKER);
    }
}
