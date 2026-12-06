package com.demoutility.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * NIS-22: the relay sends each row under its event's CloudEvents traceparent (events.md: the tracing
 * contract), so the OTel agent's producer span and Kafka header continue the customer's trace. Tracing
 * must never stop, reorder or fail a send, never leak one row's trace into the next, and never log the
 * payload. API only, no agent: a remote span context made current is visible through Span.current().
 */
@ExtendWith(OutputCaptureExtension.class)
class OutboxRelayTraceTest {

    private static final String TRACE_A = "0af7651916cd43dd8448eb211c80319c";
    private static final String TRACE_B = "4bf92f3577b34da6a3ce929d0e0e4736";
    private static final String MARKER = "Zelda Quill 12 Marker Lane";

    private static String event(String traceparentJson) {
        return "{\"id\":\"e1\",\"accountid\":\"ACC-1\",\"traceparent\":" + traceparentJson
                + ",\"data\":{\"notifyEmail\":\"marker@example.test\",\"street\":\"" + MARKER + "\"}}";
    }

    private static String valid(String traceId) {
        return event("\"00-" + traceId + "-b7ad6b7169203331-01\"");
    }

    /** Runs one drain over the rows; returns the trace id current at each send, in send order. */
    @SuppressWarnings("unchecked")
    private static List<String> drain(List<String> payloads) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        List<OutboxRelay.Row> rows = new ArrayList<>();
        for (String p : payloads) {
            rows.add(new OutboxRelay.Row(UUID.randomUUID(), "service-requests", "ACC-1", p));
        }
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(rows, List.of());
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0)).doInTransaction(null));
        List<String> seen = new ArrayList<>();
        List<String> quiet = new ArrayList<>();   // the parent the relay's own SQL runs under
        when(jdbc.update(anyString(), any(Object[].class))).thenAnswer(inv -> {
            SpanContext c = Span.current().getSpanContext();
            quiet.add(c.isValid() && !c.isSampled() ? "unsampled" : c.isValid() ? "sampled" : "none");
            return 1;
        });
        when(kafka.send(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            SpanContext c = Span.current().getSpanContext();
            seen.add(c.isValid() ? c.getTraceId() : "none");
            return CompletableFuture.completedFuture(null);
        });
        when(jdbc.queryForObject(anyString(), any(Class.class))).thenAnswer(inv -> {
            SpanContext c = Span.current().getSpanContext();
            assertThat(c.isValid() && !c.isSampled()).as("the pending count runs under the unsampled parent too").isTrue();
            return 0;
        });
        OutboxRelay.Drained d = new OutboxRelay(jdbc, tx, kafka, Duration.ofSeconds(1)).drain();
        assertThat(d.published()).as("every row published").isEqualTo(payloads.size());
        assertThat(quiet).as("the relay's own SQL runs under an unsampled parent, so the agent drops its spans")
                .hasSize(payloads.size()).containsOnly("unsampled");
        assertThat(Span.current().getSpanContext().isValid()).as("no trace left current after the drain").isFalse();
        return seen;
    }

    @Test
    void eachRowIsSentUnderItsOwnTrace() {
        assertThat(drain(List.of(valid(TRACE_A), valid(TRACE_B)))).containsExactly(TRACE_A, TRACE_B);
    }

    @Test
    void aBadTraceparentSendsUntracedAndNeverInheritsThePreviousRow() {
        List<String> seen = drain(List.of(
                valid(TRACE_A),
                event("\"not-a-traceparent\""),   // malformed
                event("null"),                    // missing
                event("42"),                      // not a string
                "{not json " + MARKER,            // not JSON at all
                valid(TRACE_B)));
        assertThat(seen).containsExactly(TRACE_A, "none", "none", "none", "none", TRACE_B);
    }

    @Test
    void neverLogsThePayload(CapturedOutput out) {
        drain(List.of("{not json " + MARKER, event("\"bad\""), valid(TRACE_A)));
        assertThat(out.getAll()).doesNotContain(MARKER).doesNotContain("marker@example.test");
    }
}
