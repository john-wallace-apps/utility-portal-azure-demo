package com.demoutility.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publishes outbox rows after their transaction committed (events.md "Outbox"): topic and key from the
 * row, the value its JSON. At-least-once: a row is marked published only after the broker acknowledged
 * it, so a crash between the two re-sends it, and consumers are idempotent on the event id. Knows nothing
 * about any domain: lifted from the Payment Processor (NIS-19) by NIS-14 so every producer shares it.
 *
 * <p>A producer that must record the publish in its own state (the Account Service's SENT_TO_BILLING)
 * passes a {@link Published} hook. It runs in the same transaction as {@code published_at}, so the two
 * commit together. A batch that fails rolls back whole, hook effects included, and its rows are re-sent:
 * a hook must therefore be idempotent (re-applied for a row already sent).
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TRACEPARENT = "traceparent";
    /**
     * NIS-22: the parent the relay's own SQL runs under. Valid but not sampled, so the agent's parent-based
     * sampler drops the poll's spans (otherwise every poll is a trace of its own); never exported.
     */
    private static final Context UNSAMPLED = Context.root().with(Span.wrap(SpanContext.create(
            "00000000000000000000000000000001", "0000000000000001", TraceFlags.getDefault(), TraceState.getDefault())));
    private static final TextMapGetter<String> ONE_VALUE = new TextMapGetter<>() {
        @Override public Iterable<String> keys(String carrier) { return List.of(TRACEPARENT); }
        @Override public String get(String carrier, String key) { return TRACEPARENT.equals(key) ? carrier : null; }
    };

    /** One outbox row. {@code payload} is the CloudEvent JSON; never log it (it is a customer's event). */
    public record Row(UUID id, String topic, String key, String payload) {}

    /** Called for each row the broker acknowledged, inside the transaction that marks it published. */
    @FunctionalInterface
    public interface Published {
        void published(Row row);
    }

    /** What one drain did: rows published, and rows still waiting when it stopped. */
    public record Drained(int published, int pending) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final KafkaTemplate<String, String> kafka;
    private final Duration sendTimeout;
    private final Published hook;

    public OutboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka, Duration sendTimeout) {
        this(jdbc, tx, kafka, sendTimeout, row -> { });
    }

    public OutboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka, Duration sendTimeout,
            Published hook) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.kafka = kafka;
        this.sendTimeout = sendTimeout;
        this.hook = hook;
    }

    /** Publishes until the outbox is empty or a send (or the hook) fails; never throws for a broker failure. */
    public Drained drain() {
        try (Scope quiet = UNSAMPLED.makeCurrent()) {
            int published = 0;
            try {
                while (true) {
                    Integer n = tx.execute(s -> batch());
                    if (n == null || n == 0) {
                        break;
                    }
                    published += n;
                }
            } catch (RuntimeException e) {
                log.warn("outbox: publishing stopped after {} events ({})", published, e.getClass().getSimpleName());
            }
            Integer pending = jdbc.queryForObject("SELECT count(*) FROM outbox WHERE published_at IS NULL", Integer.class);
            return new Drained(published, pending == null ? 0 : pending);
        }
    }

    private int batch() {
        List<Row> rows = jdbc.query("""
                SELECT id, topic, key, payload::text FROM outbox WHERE published_at IS NULL
                ORDER BY created_at, id LIMIT 100 FOR UPDATE SKIP LOCKED""",
                (rs, i) -> new Row(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4)));
        for (Row r : rows) {
            // NIS-22: send under the event's own trace (closed after the send, so never row 2 under row 1's).
            try (Scope ignored = traceOf(r.payload()).makeCurrent()) {
                kafka.send(r.topic(), r.key(), r.payload()).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new IllegalStateException("send failed", e);
            }
            jdbc.update("UPDATE outbox SET published_at = now() WHERE id = ?", r.id());
            hook.published(r);
        }
        return rows.size();
    }

    /**
     * The event's CloudEvents {@code traceparent} (events.md: the tracing contract) as an OTel context, for
     * the agent's producer span and Kafka header. Anything unreadable gives the root context: the row is
     * sent exactly as before, untraced. Reads only that field, and logs nothing: the payload is a
     * customer's event. Never the poll's unsampled context: a row without a traceparent starts a fresh trace.
     */
    static Context traceOf(String payload) {
        try {
            JsonNode tp = JSON.readTree(payload).get(TRACEPARENT);
            if (tp == null || !tp.isTextual()) {
                return Context.root();
            }
            return W3CTraceContextPropagator.getInstance().extract(Context.root(), tp.asText(), ONE_VALUE);
        } catch (Exception | LinkageError e) {
            return Context.root();
        }
    }
}
