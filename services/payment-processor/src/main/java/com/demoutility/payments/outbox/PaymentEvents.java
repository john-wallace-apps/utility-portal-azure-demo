package com.demoutility.payments.outbox;

import com.demoutility.contracts.events.CloudEvent;
import com.demoutility.contracts.events.EventIds;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.PaymentPosted;
import com.demoutility.contracts.events.Topics;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Writes one payment.posted.v1 per POSTED row into the outbox, in the caller's transaction. The id is
 * EventIds.paymentPosted (deterministic) and the insert is ON CONFLICT (id) DO NOTHING, so a resumed run
 * never writes a second event for a payment (events.md). The traceparent is derived from the run and the
 * event id, so a re-published event is byte-identical.
 */
public final class PaymentEvents {

    static final ObjectMapper JSON = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private PaymentEvents() {}

    public static CloudEvent<PaymentPosted> event(UUID runId, PaymentPosted data) {
        String id = EventIds.paymentPosted(data.paymentId());
        return CloudEvent.of(id, EventTypes.SOURCE_PAYMENT_PROCESSOR, EventTypes.PAYMENT_POSTED, data.paymentId(),
                data.postedAt(), traceparent(runId, id), data.accountId(), data);
    }

    static String traceparent(UUID runId, String eventId) {
        String trace = runId.toString().replace("-", "");
        String span = eventId.replace("-", "").substring(0, 16);
        return "00-" + trace + "-" + span + "-01";
    }

    /** Inserts the event; returns false when it was already there (a resume). */
    public static boolean insert(JdbcTemplate jdbc, UUID runId, PaymentPosted data) {
        CloudEvent<PaymentPosted> e = event(runId, data);
        try {
            return jdbc.update("""
                    INSERT INTO outbox (id, topic, key, payload) VALUES (?, ?, ?, ?::jsonb)
                    ON CONFLICT (id) DO NOTHING""",
                    UUID.fromString(e.id()), Topics.PAYMENTS, e.accountid(), JSON.writeValueAsString(e)) == 1;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("could not serialise event " + e.id(), ex);
        }
    }
}
