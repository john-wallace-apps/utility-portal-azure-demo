package com.demoutility.cis.requests;

import com.demoutility.cis.workqueue.WorkQueue;
import com.demoutility.contracts.events.CloudEvent;
import com.demoutility.contracts.events.EventGuards;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.ServiceRequestRequested;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.TolerantReader;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * service-request.requested.v1 into cis.work_item (ADR-007, events.md). The event is thin (ADR-008): the
 * details come from the Account Service's /internal lookup, whose account must equal the event's.
 *
 * <p>Once only (AC #4): the processed_event row and the work item commit together, and the work item is
 * also unique on its request id, so a relay re-send or a redelivery creates nothing new. A lookup that is
 * down is retried until it works (LookupUnavailable; DeadLetters); an unknown request, another account's,
 * or an unreadable record is dead-lettered after 3 attempts (Refused).
 *
 * <p>Class 4: logs and exception messages carry event and request ids only, never the lookup's answer.
 */
@Component
public class RequestConsumer {

    /**
     * The processed_event consumer name and the listener id. Renaming it would re-apply every old event: never
     * change it. NOT the consumer group: idIsGroup = false keeps the group mock-cis (spring.kafka.consumer.group-id).
     */
    static final String CONSUMER = "mock-cis.service-requests";

    private static final Logger log = LoggerFactory.getLogger(RequestConsumer.class);
    private static final ObjectMapper READER = TolerantReader.mapper();
    /** The contract's request-id pattern (account-api.openapi.yaml): anything else never reaches the lookup. */
    private static final java.util.regex.Pattern REQUEST_ID = java.util.regex.Pattern.compile("^SR-[0-9]{5,}$");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final AccountLookup lookup;
    private final WorkQueue queue;
    private final Clock clock;

    public RequestConsumer(JdbcTemplate jdbc, TransactionTemplate tx, AccountLookup lookup, WorkQueue queue, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.lookup = lookup;
        this.queue = queue;
        this.clock = clock;
    }

    @KafkaListener(id = CONSUMER, idIsGroup = false, topics = Topics.SERVICE_REQUESTS)
    public void onRequested(String value) {
        JsonNode tree = tree(value);
        if (!EventTypes.SERVICE_REQUEST_REQUESTED.equals(tree.path("type").asText(""))) {
            log.info("requests: ignored an event of another type (id {})", tree.path("id").asText("?"));
            return;
        }
        CloudEvent<ServiceRequestRequested> e = read(tree);
        EventGuards.requireAccountMatch(e);
        UUID eventId = UUID.fromString(e.id());
        if (seen(eventId)) {
            log.info("requests: event {} already applied", e.id());
            return; // spares the lookup; the insert below is the guard
        }
        ServiceRequestRequested r = e.data();
        if (!REQUEST_ID.matcher(r.requestId()).matches()) {
            // An empty or malformed id would reach another route, get a bare 404 and retry forever (NIS-17 R3-F1).
            throw refused(new Refused(e.id(), "requestId does not match the contract's pattern"));
        }
        AccountLookup.Found found;
        try {
            found = lookup.find(r.requestId());
        } catch (LookupUnavailable u) {
            log.warn("requests: {}; retrying (event {})", u.getMessage(), e.id());
            throw u;
        } catch (Refused x) {
            throw refused(x);
        }
        if (!found.accountId().equals(e.accountid())) {
            throw refused(new Refused(e.id(), "the lookup's account differs from the event's"));
        }
        ObjectNode payload = found.details().deepCopy();
        // One home for notifyEmail: the event's required boolean (the details hold it only if the customer sent it).
        payload.put("notifyEmail", r.notifyEmail());
        if (e.traceparent() != null) {
            payload.put("traceparent", e.traceparent());
        }
        boolean created = Boolean.TRUE.equals(tx.execute(s -> {
            int fresh = jdbc.update("INSERT INTO processed_event (consumer, event_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    CONSUMER, eventId);
            return fresh == 1 && queue.receive(r.requestId(), e.accountid(), r.type(), r.submittedAt(), payload, clock.instant());
        }));
        log.info("requests: event {} for request {} {}", e.id(), r.requestId(), created ? "queued" : "already queued");
    }

    /**
     * Spring logs nothing about a record it dead-letters, so say why here (ids and a fixed reason only). Logged
     * on each attempt, before the error handler decides: the record reaches the DLT once all attempts fail.
     */
    private static Refused refused(Refused x) {
        log.warn("requests: attempt refused ({}); the record is dead-lettered once {} attempts fail", x.getMessage(),
                com.demoutility.messaging.DeadLetters.ATTEMPTS);
        return x;
    }

    private boolean seen(UUID eventId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM processed_event WHERE consumer = ? AND event_id = ?",
                Integer.class, CONSUMER, eventId);
        return n != null && n > 0;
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

    private static CloudEvent<ServiceRequestRequested> read(JsonNode tree) {
        try {
            CloudEvent<ServiceRequestRequested> e = READER.convertValue(tree, new TypeReference<>() {});
            if (e.data().requestId() == null || e.data().type() == null || e.data().submittedAt() == null) {
                throw new Refused(e.id(), "lacks requestId, type or submittedAt");
            }
            return e;
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new Refused(tree.path("id").asText("?"), "does not match its event type");
        }
    }
}
