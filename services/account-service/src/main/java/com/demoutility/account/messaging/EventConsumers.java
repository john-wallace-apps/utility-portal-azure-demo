package com.demoutility.account.messaging;

import com.demoutility.account.activity.Activity;
import com.demoutility.account.requests.ServiceRequestStore;
import com.demoutility.contracts.events.AccountScoped;
import com.demoutility.contracts.events.CloudEvent;
import com.demoutility.contracts.events.Enums.RequestStatus;
import com.demoutility.contracts.events.EventGuards;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.PaymentPosted;
import com.demoutility.contracts.events.ServiceRequestConfirmed;
import com.demoutility.contracts.events.ServiceRequestRejected;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.TolerantReader;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The Account Service's two consumers (events.md "Delivery rules"): service-request-results moves a
 * request to CONFIRMED or REJECTED; payments adds a PAYMENT row to the Overview feed. Each event is
 * applied once: its processed_event row is written in the SAME transaction as the effect, so a duplicate
 * delivery (at-least-once) changes nothing. Tolerant readers (unknown fields ignored).
 *
 * <p>Never applied, and dead-lettered after 3 attempts (DeadLetters): an envelope whose account differs
 * from its data's; a result for an unknown request or for another account's request; an unreadable
 * record. Class 4: exceptions and logs carry event ids only, never a payload, an account or a parser
 * message (the dead-letter record's headers carry the exception message).
 */
@Component
public class EventConsumers {

    /**
     * processed_event consumer names, and the listener ids. Renaming one would re-apply every old event: never
     * change them. NOT the consumer group: idIsGroup = false keeps both listeners in group account-service
     * (spring.kafka.consumer.group-id; events.md names groups after the consuming service). Found driving NIS-14.
     */
    static final String RESULTS = "account-service.service-request-results";
    static final String PAYMENTS = "account-service.payments";

    private static final Logger log = LoggerFactory.getLogger(EventConsumers.class);
    private static final ObjectMapper READER = TolerantReader.mapper();

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ServiceRequestStore requests;
    private final Activity activity;

    public EventConsumers(JdbcTemplate jdbc, TransactionTemplate tx, ServiceRequestStore requests, Activity activity) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.requests = requests;
        this.activity = activity;
    }

    /** Thrown for an event that must never be applied; its message is an id and a fixed reason only. */
    static final class Refused extends RuntimeException {
        Refused(String eventId, String reason) {
            super("event " + eventId + ": " + reason);
        }
    }

    @KafkaListener(id = RESULTS, idIsGroup = false, topics = Topics.SERVICE_REQUEST_RESULTS)
    public void onResult(String value) {
        JsonNode tree = tree(value);
        String type = tree.path("type").asText("");
        if (EventTypes.SERVICE_REQUEST_CONFIRMED.equals(type)) {
            CloudEvent<ServiceRequestConfirmed> e = read(tree, new TypeReference<>() {});
            apply(RESULTS, e, () -> decide(e, e.data().requestId(), RequestStatus.CONFIRMED, null, null,
                    e.data().confirmedAt()));
        } else if (EventTypes.SERVICE_REQUEST_REJECTED.equals(type)) {
            CloudEvent<ServiceRequestRejected> e = read(tree, new TypeReference<>() {});
            // The canned text for the code, from contracts-java (the record refuses any other text).
            apply(RESULTS, e, () -> decide(e, e.data().requestId(), RequestStatus.REJECTED,
                    e.data().reasonCode().name(), e.data().reasonCode().customerText(), e.data().rejectedAt()));
        } else {
            log.info("results: ignored an event of another type (id {})", tree.path("id").asText("?"));
        }
    }

    @KafkaListener(id = PAYMENTS, idIsGroup = false, topics = Topics.PAYMENTS)
    public void onPayment(String value) {
        JsonNode tree = tree(value);
        if (!EventTypes.PAYMENT_POSTED.equals(tree.path("type").asText(""))) {
            log.info("payments: ignored an event of another type (id {})", tree.path("id").asText("?"));
            return;
        }
        CloudEvent<PaymentPosted> e = read(tree, new TypeReference<>() {});
        PaymentPosted p = e.data();
        apply(PAYMENTS, e, () -> activity.payment(p.accountId(), p.paymentId(), p.amount(), p.fileName(), p.postedAt()));
    }

    private void decide(CloudEvent<?> e, String requestId, RequestStatus decision, String code, String text,
            java.time.Instant at) {
        String owner = requests.accountOf(requestId).orElseThrow(() -> new Refused(e.id(), "unknown request"));
        if (!owner.equals(e.accountid())) {
            throw new Refused(e.id(), "the request belongs to another account");
        }
        if (requests.decide(requestId, owner, decision, code, text, at).isEmpty()) {
            log.info("results: request {} already decided; event {} changes nothing", requestId, e.id());
        }
    }

    /** The guard, then once-only: processed_event and the effect commit together, or neither does. */
    private void apply(String consumer, CloudEvent<? extends AccountScoped> e, Runnable effect) {
        EventGuards.requireAccountMatch(e);
        tx.executeWithoutResult(s -> {
            int fresh = jdbc.update("INSERT INTO processed_event (consumer, event_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    consumer, UUID.fromString(e.id()));
            if (fresh == 1) {
                effect.run();
            }
        });
    }

    private static JsonNode tree(String value) {
        try {
            JsonNode tree = READER.readTree(value);
            if (tree == null || !tree.isObject()) {
                throw new Refused("?", "not a JSON object");
            }
            return tree;
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new Refused("?", "unreadable JSON"); // never the parser's message: it quotes the payload
        }
    }

    private static <T> T read(JsonNode tree, TypeReference<T> type) {
        try {
            return READER.convertValue(tree, type);
        } catch (IllegalArgumentException ex) {
            throw new Refused(tree.path("id").asText("?"), "does not match its event type");
        }
    }
}
