package com.demoutility.payments.outbox;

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
 * about payments, so the next producer can lift it into a shared module.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    record Row(UUID id, String topic, String key, String payload) {}

    /** What one drain did: rows published, and rows still waiting when it stopped. */
    public record Drained(int published, int pending) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final KafkaTemplate<String, String> kafka;
    private final Duration sendTimeout;

    public OutboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String, String> kafka, Duration sendTimeout) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.kafka = kafka;
        this.sendTimeout = sendTimeout;
    }

    /** Publishes until the outbox is empty or a send fails; never throws for a broker failure. */
    public Drained drain() {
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

    private int batch() {
        List<Row> rows = jdbc.query("""
                SELECT id, topic, key, payload::text FROM outbox WHERE published_at IS NULL
                ORDER BY created_at, id LIMIT 100 FOR UPDATE SKIP LOCKED""",
                (rs, i) -> new Row(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4)));
        for (Row r : rows) {
            try {
                kafka.send(r.topic(), r.key(), r.payload()).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new IllegalStateException("send failed", e);
            }
            jdbc.update("UPDATE outbox SET published_at = now() WHERE id = ?", r.id());
        }
        return rows.size();
    }
}
