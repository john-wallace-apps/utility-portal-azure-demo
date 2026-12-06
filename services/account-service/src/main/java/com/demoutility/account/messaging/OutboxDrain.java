package com.demoutility.account.messaging;

import com.demoutility.messaging.OutboxRelay;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Drains the outbox on a fixed delay (OUTBOX_POLL_MS). drain() never throws, so a broker outage only waits. */
@Component
public class OutboxDrain {

    private final OutboxRelay relay;

    @Autowired
    public OutboxDrain(OutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${demo.outbox.poll-ms}")
    public void drain() {
        relay.drain();
    }

    /** The event's subject (the request id); an unreadable row fails the batch, which rolls back and retries. */
    static String subject(ObjectMapper json, OutboxRelay.Row row) {
        try {
            JsonNode subject = json.readTree(row.payload()).get("subject");
            if (subject == null || !subject.isTextual()) {
                throw new IllegalStateException("outbox row " + row.id() + " has no subject");
            }
            return subject.textValue();
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("outbox row " + row.id() + " unreadable");
        }
    }
}
