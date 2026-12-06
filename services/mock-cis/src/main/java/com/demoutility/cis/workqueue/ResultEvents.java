package com.demoutility.cis.workqueue;

import com.demoutility.contracts.events.CloudEvent;
import com.demoutility.contracts.events.EventIds;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.ServiceRequestConfirmed;
import com.demoutility.contracts.events.ServiceRequestRejected;
import com.demoutility.contracts.events.Topics;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Writes a decision's result event into cis.outbox, in the caller's (the decision's) transaction. The id
 * is EventIds' (deterministic per request) and the insert is ON CONFLICT (id) DO NOTHING, so however
 * often a decision is retried, one event exists (events.md "Deterministic ids"). The relay publishes it.
 *
 * <p>The traceparent continues the customer's trace: the requested event's trace id, with the span derived
 * from the event id, so a re-published event is byte-identical. A work item without one (the seed) uses
 * the event id as its trace.
 */
final class ResultEvents {

    private static final ObjectMapper JSON = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final Pattern TRACEPARENT = Pattern.compile("^00-([0-9a-f]{32})-[0-9a-f]{16}-[0-9a-f]{2}$");

    private ResultEvents() {}

    static void confirmed(JdbcTemplate jdbc, ServiceRequestConfirmed data, String requestTrace) {
        String id = EventIds.requestConfirmed(data.requestId());
        insert(jdbc, CloudEvent.of(id, EventTypes.SOURCE_MOCK_CIS, EventTypes.SERVICE_REQUEST_CONFIRMED,
                data.requestId(), data.confirmedAt(), traceparent(requestTrace, id), data.accountId(), data));
    }

    static void rejected(JdbcTemplate jdbc, ServiceRequestRejected data, String requestTrace) {
        String id = EventIds.requestRejected(data.requestId());
        insert(jdbc, CloudEvent.of(id, EventTypes.SOURCE_MOCK_CIS, EventTypes.SERVICE_REQUEST_REJECTED,
                data.requestId(), data.rejectedAt(), traceparent(requestTrace, id), data.accountId(), data));
    }

    static String traceparent(String requestTrace, String eventId) {
        String hex = eventId.replace("-", "");
        var m = requestTrace == null ? null : TRACEPARENT.matcher(requestTrace);
        String trace = m != null && m.matches() ? m.group(1) : hex;
        return "00-" + trace + "-" + hex.substring(0, 16) + "-01";
    }

    private static void insert(JdbcTemplate jdbc, CloudEvent<?> e) {
        try {
            jdbc.update("INSERT INTO outbox (id, topic, key, payload) VALUES (?, ?, ?, ?::jsonb) ON CONFLICT (id) DO NOTHING",
                    UUID.fromString(e.id()), Topics.SERVICE_REQUEST_RESULTS, e.accountid(), JSON.writeValueAsString(e));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("could not serialise event " + e.id()); // no cause: it may quote data
        }
    }
}
