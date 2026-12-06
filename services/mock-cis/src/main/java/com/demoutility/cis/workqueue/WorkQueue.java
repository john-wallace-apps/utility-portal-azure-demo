package com.demoutility.cis.workqueue;

import com.demoutility.contracts.events.Enums.ConfirmedBy;
import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import com.demoutility.contracts.events.ServiceRequestConfirmed;
import com.demoutility.contracts.events.ServiceRequestRejected;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * cis.work_item, the confirmation queue (ADR-007), and the one place a request is decided.
 *
 * <p>Decide once (AC #7): confirm, reject and auto-confirm are each one conditional UPDATE from PENDING,
 * with the result event written to the outbox in the SAME transaction. Two deciders racing on an item:
 * one update wins, the other changes no row and publishes nothing. Every event field comes from the stored
 * row, never from the caller (NIS-17 counsel, Security #3).
 *
 * <p>Class 4: payload holds addresses and a phone number, and reason_text is the clerk's own words; neither
 * is ever logged, and neither ever reaches an event (the rejected event carries the canned text for its
 * code: ServiceRequestRejected refuses any other).
 */
@Component
public class WorkQueue {

    /** payload key for the requested event's traceparent: kept for the result's trace, never served. */
    static final String TRACE_KEY = "traceparent";

    /** The outcome of a decision. */
    public sealed interface Decision permits Decided, AlreadyDecided, Unknown {}

    public record Decided(Item item) implements Decision {}

    public record AlreadyDecided() implements Decision {}

    public record Unknown() implements Decision {}

    /** One work item as stored (payload without the trace key). */
    public record Item(String requestId, String accountId, RequestType type, String status, Instant submittedAt,
            Instant receivedAt, Instant decidedAt, String decidedBy, String cisOrderNumber, String reasonCode,
            String reasonText, JsonNode details) {}

    private static final String COLUMNS = """
            request_id, account_id, type, status, submitted_at, received_at, decided_at, decided_by,
            cis_order_number, reason_code, reason_text, payload::text""";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;

    public WorkQueue(JdbcTemplate jdbc, TransactionTemplate tx, ObjectMapper json) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
    }

    /** A new PENDING item, once per request id (in the consumer's transaction). False if it already exists. */
    public boolean receive(String requestId, String accountId, RequestType type, Instant submittedAt, ObjectNode payload,
            Instant receivedAt) {
        return jdbc.update("""
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at)
                VALUES (?, ?, ?, ?::jsonb, ?, 'PENDING', ?) ON CONFLICT (request_id) DO NOTHING""",
                requestId, accountId, type.name(), payload.toString(), Timestamp.from(submittedAt),
                Timestamp.from(receivedAt)) == 1;
    }

    public Decision confirm(String requestId, ConfirmedBy by, Instant at) {
        return tx.execute(s -> {
            List<Row> won = jdbc.query("""
                    UPDATE work_item SET status = 'CONFIRMED', decided_at = ?, decided_by = ?, cis_order_number = ?
                    WHERE request_id = ? AND status = 'PENDING'
                    RETURNING account_id, type, payload->>'notifyEmail', payload->>'traceparent'""",
                    WorkQueue::row, Timestamp.from(at), by.name(), orderNumber(requestId), requestId);
            if (won.isEmpty()) {
                return lost(requestId);
            }
            Row r = won.get(0);
            ResultEvents.confirmed(jdbc, new ServiceRequestConfirmed(requestId, r.accountId, r.type, r.notifyEmail, at, by,
                    orderNumber(requestId)), r.trace);
            return new Decided(find(requestId).orElseThrow());
        });
    }

    /** The clerk's text is stored for the ops view only; the event carries the canned text for the code. */
    public Decision reject(String requestId, RejectReasonCode code, String clerkText, Instant at) {
        return tx.execute(s -> {
            List<Row> won = jdbc.query("""
                    UPDATE work_item SET status = 'REJECTED', decided_at = ?, decided_by = 'CLERK', reason_code = ?,
                           reason_text = ?
                    WHERE request_id = ? AND status = 'PENDING'
                    RETURNING account_id, type, payload->>'notifyEmail', payload->>'traceparent'""",
                    WorkQueue::row, Timestamp.from(at), code.name(), clerkText, requestId);
            if (won.isEmpty()) {
                return lost(requestId);
            }
            Row r = won.get(0);
            ResultEvents.rejected(jdbc, ServiceRequestRejected.of(requestId, r.accountId, r.type, r.notifyEmail, at, code),
                    r.trace);
            return new Decided(find(requestId).orElseThrow());
        });
    }

    public Optional<Item> find(String requestId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM work_item WHERE request_id = ?", this::item, requestId)
                .stream().findFirst();
    }

    /** Oldest first (the queue's order). */
    public List<Item> list(String status, int limit) {
        return jdbc.query("SELECT " + COLUMNS + " FROM work_item WHERE status = ? ORDER BY received_at, request_id LIMIT ?",
                this::item, status, limit);
    }

    /** PENDING items received at or before the cutoff, oldest first: auto-confirm's candidates. */
    public List<String> dueBefore(Instant cutoff, int limit) {
        return jdbc.queryForList("""
                SELECT request_id FROM work_item WHERE status = 'PENDING' AND received_at <= ?
                ORDER BY received_at, request_id LIMIT ?""", String.class, Timestamp.from(cutoff), limit);
    }

    /**
     * The CIS order number, derived from the request id (SR-10482 → CIS-810482): deterministic, so a retry
     * gets the same one; the leading 8 keeps it clear of the seed's CIS-77xxxx; needs no sequence (no schema
     * change; NIS-17 counsel, Architect).
     */
    static String orderNumber(String requestId) {
        return "CIS-8" + requestId.replaceAll("[^0-9]", "");
    }

    private Decision lost(String requestId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM work_item WHERE request_id = ?", Integer.class, requestId);
        return n != null && n > 0 ? new AlreadyDecided() : new Unknown();
    }

    private record Row(String accountId, RequestType type, boolean notifyEmail, String trace) {}

    private static Row row(ResultSet rs, int i) throws SQLException {
        // notifyEmail is the requested event's own (written into the payload when consumed); a seeded item
        // without one defaults to true, as the Account Service does for a request that omits it.
        String notify = rs.getString(3);
        return new Row(rs.getString(1), RequestType.valueOf(rs.getString(2)), notify == null || Boolean.parseBoolean(notify),
                rs.getString(4));
    }

    private Item item(ResultSet rs, int i) throws SQLException {
        JsonNode payload;
        try {
            payload = json.readTree(rs.getString(12));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("work item " + rs.getString(1) + " has an unreadable payload");
        }
        if (payload instanceof ObjectNode o) {
            o.remove(TRACE_KEY);
        }
        return new Item(rs.getString(1), rs.getString(2), RequestType.valueOf(rs.getString(3)), rs.getString(4),
                instant(rs, 5), instant(rs, 6), instant(rs, 7), rs.getString(8), rs.getString(9), rs.getString(10),
                rs.getString(11), payload);
    }

    private static Instant instant(ResultSet rs, int col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
