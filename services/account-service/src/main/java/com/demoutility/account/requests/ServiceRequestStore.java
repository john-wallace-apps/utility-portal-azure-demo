package com.demoutility.account.requests;

import com.demoutility.contracts.events.Enums.RequestStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Every statement on schema account's service_request, service_request_step, activity and outbox
 * (database.md). Class 2: every customer read binds the token's account id; the one unscoped read
 * ({@link #internal}) serves only the Mock CIS's /internal route. Class 4: payloads are read and written,
 * never logged; exceptions carry ids only.
 */
@Component
public class ServiceRequestStore {

    /** A request found by its idempotency key: its id and stored canonical details. */
    public record Keyed(String id, JsonNode details) {}

    /** The internal view: whose request it is and its details (stop address resolved). */
    public record Internal(String requestId, String accountId, JsonNode details) {}

    /** What a decision or a publish changed: the request's type and account, when a row changed. */
    public record Changed(String accountId, String type) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ServiceRequestStore(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<Keyed> byKey(String accountId, String key) {
        return jdbc.query("SELECT id, payload::text FROM service_request WHERE account_id = ? AND idempotency_key = ?",
                rs -> rs.next() ? Optional.of(new Keyed(rs.getString(1), read(rs.getString(2)))) : Optional.empty(),
                accountId, key);
    }

    public String nextId() {
        return "SR-" + jdbc.queryForObject("SELECT nextval('service_request_number')", Long.class);
    }

    /** The new request, checked: status CHECKED with its SUBMITTED and CHECKED steps at {@code at}. */
    public void insertChecked(String id, String accountId, String type, JsonNode details, String correlationId,
            String key, Instant at) {
        Timestamp t = Timestamp.from(at);
        jdbc.update("""
                INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                                             created_at, updated_at)
                VALUES (?, ?, ?, 'CHECKED', ?::jsonb, ?, ?, ?, ?)""",
                id, accountId, type, write(details), correlationId, key, t, t);
        jdbc.update("INSERT INTO service_request_step (request_id, step, at) VALUES (?, 'SUBMITTED', ?), (?, 'CHECKED', ?)",
                id, t, id, t);
        activity(accountId, id, type, RequestStatus.CHECKED, at);
    }

    public void insertOutbox(UUID id, String topic, String key, String payload) {
        jdbc.update("INSERT INTO outbox (id, topic, key, payload) VALUES (?, ?, ?, ?::jsonb) ON CONFLICT (id) DO NOTHING",
                id, topic, key, payload);
    }

    /**
     * The relay published the request's event: CHECKED becomes SENT_TO_BILLING. Only from CHECKED, so a
     * re-send, or a relay that commits after the decision arrived, never moves a request back (NIS-14
     * counsel R1). The step is inserted once.
     */
    public void sentToBilling(String requestId, Instant at) {
        jdbc.update("INSERT INTO service_request_step (request_id, step, at) VALUES (?, 'SENT_TO_BILLING', ?) "
                + "ON CONFLICT DO NOTHING", requestId, Timestamp.from(at));
        changed("""
                UPDATE service_request SET status = 'SENT_TO_BILLING', updated_at = ?
                 WHERE id = ? AND status = 'CHECKED' RETURNING account_id, type""", Timestamp.from(at), requestId)
                .ifPresent(c -> activity(c.accountId(), requestId, c.type(), RequestStatus.SENT_TO_BILLING, at));
    }

    /**
     * A decision for the request, applied only while it is open (not CONFIRMED or REJECTED) and only for
     * the account the event names, so a decided request stays decided and one account's event never
     * touches another's request. Returns what changed, or empty when nothing did.
     */
    public Optional<Changed> decide(String requestId, String accountId, RequestStatus decision, String reasonCode,
            String reasonText, Instant at) {
        Optional<Changed> changed = changed("""
                UPDATE service_request
                   SET status = ?, reject_reason_code = ?, reject_reason_text = ?, updated_at = ?
                 WHERE id = ? AND account_id = ? AND status NOT IN (%s)
                RETURNING account_id, type""".formatted(OpenRequests.CLOSED_STATUSES),
                decision.name(), reasonCode, reasonText, Timestamp.from(at), requestId, accountId);
        changed.ifPresent(c -> {
            // A result can beat the relay's commit: the timeline still shows four steps (NIS-14 plan).
            jdbc.update("""
                    INSERT INTO service_request_step (request_id, step, at) VALUES (?, 'SENT_TO_BILLING', ?), (?, ?, ?)
                    ON CONFLICT DO NOTHING""", requestId, Timestamp.from(at), requestId, decision.name(), Timestamp.from(at));
            activity(c.accountId(), requestId, c.type(), decision, at);
        });
        return changed;
    }

    /** Whose request this is, or empty for an unknown id. */
    public Optional<String> accountOf(String requestId) {
        return jdbc.query("SELECT account_id FROM service_request WHERE id = ?",
                rs -> rs.next() ? Optional.of(rs.getString(1)) : Optional.empty(), requestId);
    }

    /** One feed row per request: inserted, or updated in place (the table's activity_one_per_object). */
    private void activity(String accountId, String requestId, String type, RequestStatus status, Instant at) {
        jdbc.update("""
                INSERT INTO activity (account_id, kind, request_id, request_type, request_status, occurred_at)
                VALUES (?, 'REQUEST', ?, ?, ?, ?)
                ON CONFLICT ON CONSTRAINT activity_one_per_object
                DO UPDATE SET request_status = EXCLUDED.request_status, occurred_at = EXCLUDED.occurred_at""",
                accountId, requestId, type, status.name(), Timestamp.from(at));
    }

    /** The account's request as account-api's ServiceRequest, or empty when it is not this account's. */
    public Optional<ObjectNode> view(String accountId, String requestId) {
        // The row is read and its connection released BEFORE the steps are read: a query nested in an open
        // result set takes a second pooled connection outside a transaction, and concurrent replays then
        // exhaust the pool (found by concurrentSubmitsWithOneKeyMakeOneRequest).
        return jdbc.query("""
                SELECT id, type, status, correlation_id, created_at, reject_reason_code, reject_reason_text, payload::text
                  FROM service_request WHERE id = ? AND account_id = ?""",
                rs -> rs.next() ? Optional.of(row(rs)) : Optional.<Row>empty(), requestId, accountId)
                .map(this::view);
    }

    /** The Mock CIS's lookup (account-internal.openapi.yaml): unscoped, served only on /internal. */
    public Optional<Internal> internal(String requestId) {
        return jdbc.query("SELECT id, account_id, payload::text FROM service_request WHERE id = ?",
                rs -> rs.next() ? Optional.of(new Internal(rs.getString(1), rs.getString(2), read(rs.getString(3))))
                        : Optional.empty(), requestId);
    }

    private record Row(String id, String type, RequestStatus status, String correlationId, Instant createdAt,
            String reasonCode, String reasonText, String payload) {}

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getString("id"), rs.getString("type"), RequestStatus.valueOf(rs.getString("status")),
                rs.getString("correlation_id"), rs.getTimestamp("created_at").toInstant(),
                rs.getString("reject_reason_code"), rs.getString("reject_reason_text"), rs.getString("payload"));
    }

    private ObjectNode view(Row row) {
        Map<RequestStatus, Instant> steps = new EnumMap<>(RequestStatus.class);
        jdbc.query("SELECT step, at FROM service_request_step WHERE request_id = ?",
                (ResultSet r) -> {
                    steps.put(RequestStatus.valueOf(r.getString(1)), r.getTimestamp(2).toInstant());
                }, row.id());
        RequestStatus status = row.status();
        ObjectNode v = json.createObjectNode();
        v.put("id", row.id());
        v.put("type", row.type());
        v.put("status", status.name());
        v.put("correlationId", row.correlationId());
        v.put("submittedAt", row.createdAt().toString());
        ArrayNode timeline = v.putArray("timeline");
        RequestStatus last = status == RequestStatus.REJECTED ? RequestStatus.REJECTED : RequestStatus.CONFIRMED;
        for (RequestStatus step : List.of(RequestStatus.SUBMITTED, RequestStatus.CHECKED, RequestStatus.SENT_TO_BILLING, last)) {
            ObjectNode s = timeline.addObject().put("step", step.name());
            Instant at = steps.get(step);
            if (at == null) {
                s.putNull("at");
            } else {
                s.put("at", at.toString());
            }
        }
        if (status == RequestStatus.REJECTED) {
            Instant at = steps.get(RequestStatus.REJECTED);
            v.putObject("rejection").put("reasonCode", row.reasonCode()).put("reasonText", row.reasonText())
                    .put("at", at == null ? null : at.toString());
        } else {
            v.putNull("rejection");
        }
        v.set("details", read(row.payload()));
        return v;
    }

    private Optional<Changed> changed(String sql, Object... args) {
        return jdbc.query(sql, rs -> rs.next() ? Optional.of(new Changed(rs.getString(1), rs.getString(2)))
                : Optional.empty(), args);
    }

    private JsonNode read(String text) {
        try {
            return json.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("stored payload unreadable"); // never the parser's message (class 4)
        }
    }

    private String write(JsonNode node) {
        try {
            return json.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("payload not serialisable");
        }
    }
}
