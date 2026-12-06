package com.demoutility.account.requests;

import com.demoutility.account.cis.CisClient;
import com.demoutility.account.cis.CisClient.Relayed;
import com.demoutility.account.cis.ServiceAddresses;
import com.demoutility.account.requests.NewRequestValidator.FieldError;
import com.demoutility.contracts.events.CloudEvent;
import com.demoutility.contracts.events.Enums.Delivery;
import com.demoutility.contracts.events.Enums.FinalReading;
import com.demoutility.contracts.events.Enums.RequestType;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.ServiceRequestRequested;
import com.demoutility.contracts.events.Topics;
import com.demoutility.messaging.TolerantReader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Submitting and reading service requests (account-api.openapi.yaml, architecture §3.1). The account is
 * always the caller's, from CurrentAccount (class 2). Submit: check the body, answer an idempotent retry
 * from the stored request, check the address and the service address with the CIS, then write the
 * request, its steps, its feed row and its outbox event in ONE transaction (events.md "Outbox").
 */
@Service
public class ServiceRequests {

    /** What a submit answers: 202 with the request, 409, or 422 with errors. */
    public sealed interface Outcome permits Accepted, Conflict, Invalid {}

    public record Accepted(ObjectNode request) implements Outcome {}

    public record Conflict() implements Outcome {}

    public record Invalid(List<FieldError> errors) implements Outcome {}

    static final String NOT_SERVICEABLE = "We don't provide gas service at that address.";
    static final String CHECK_ADDRESS = "Check this address.";

    private static final ObjectMapper EVENTS = TolerantReader.mapper();

    private final NewRequestValidator validator;
    private final ServiceRequestStore store;
    private final ServiceAddresses addresses;
    private final CisClient cis;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ServiceRequests(ServiceRequestStore store, ServiceAddresses addresses, CisClient cis, TransactionTemplate tx,
            Clock clock) {
        this.validator = new NewRequestValidator(clock);
        this.store = store;
        this.addresses = addresses;
        this.cis = cis;
        this.tx = tx;
        this.clock = clock;
    }

    public Outcome submit(String accountId, UUID key, JsonNode body, String traceparent) {
        NewRequestValidator.Checked checked = validator.check(body);
        if (!checked.ok()) {
            return new Invalid(checked.errors());
        }
        ObjectNode submitted = checked.body();
        Optional<Outcome> replay = replay(accountId, key, submitted);
        if (replay.isPresent()) {
            return replay.get();
        }
        ObjectNode details = submitted.deepCopy();
        List<FieldError> errors = new ArrayList<>();
        if (details.has("stop")) {
            // Unknown and another account's id are the same empty answer: ONE fixed 422 (no existence oracle).
            addresses.owned(accountId, details.path("stop").path("serviceAddressId").asText())
                    .ifPresentOrElse(a -> ((ObjectNode) details.get("stop")).set("address", a.get("address")),
                            () -> errors.add(new FieldError("/stop/serviceAddressId", NewRequestValidator.SERVICE_ADDRESS)));
        }
        if (details.has("start")) {
            errors.addAll(serviceable(details.path("start").path("address")));
        }
        if (!errors.isEmpty()) {
            return new Invalid(List.copyOf(errors));
        }
        String correlationId = Trace.idFrom(traceparent);
        try {
            return new Accepted(tx.execute(s -> create(accountId, key, details, correlationId)));
        } catch (DuplicateKeyException e) {
            if (!idempotencyClash(e)) {
                throw e;
            }
            // A concurrent submit with the same key won: answer from its row, as any retry is answered.
            return replay(accountId, key, submitted).orElseThrow(() -> e);
        }
    }

    /** Only the (account, key) constraint means "another submit with this key won"; any other clash is a bug. */
    private static boolean idempotencyClash(DuplicateKeyException e) {
        return e.getMostSpecificCause() instanceof org.postgresql.util.PSQLException p
                && p.getServerErrorMessage() != null
                && "service_request_idempotency".equals(p.getServerErrorMessage().getConstraint());
    }

    public Optional<ObjectNode> get(String accountId, String requestId) {
        return store.view(accountId, requestId);
    }

    /**
     * The same key: the same body returns the original request as it is NOW (its current status); another
     * body is 409. The stored details carry the resolved stop address, which the customer never sent, so
     * it is removed before comparing.
     */
    private Optional<Outcome> replay(String accountId, UUID key, ObjectNode submitted) {
        return store.byKey(accountId, key.toString()).map(found -> {
            ObjectNode stored = found.details().deepCopy();
            if (stored.get("stop") instanceof ObjectNode stop) {
                stop.remove("address");
            }
            return stored.equals(submitted)
                    ? new Accepted(store.view(accountId, found.id()).orElseThrow())
                    : new Conflict();
        });
    }

    /** The CIS check (the one home of serviceability): not serviceable, or its 422, is a 422 here. */
    private List<FieldError> serviceable(JsonNode address) {
        ObjectNode check = EVENTS.createObjectNode();
        check.set("address", address);
        Relayed answer = cis.checkAddress(check.toString());
        if (answer.status() == 422) {
            // The CIS points into ITS body (/address/...); the customer's field is /start/address/...
            List<FieldError> errors = new ArrayList<>();
            for (JsonNode e : answer.body().path("errors")) {
                String pointer = e.path("pointer").asText("");
                errors.add(new FieldError(pointer.startsWith("/address") ? "/start" + pointer : "/start/address", CHECK_ADDRESS));
            }
            return errors.isEmpty() ? List.of(new FieldError("/start/address", CHECK_ADDRESS)) : errors;
        }
        return answer.body().path("serviceable").asBoolean(false)
                ? List.of()
                : List.of(new FieldError("/start/address", NOT_SERVICEABLE));
    }

    private ObjectNode create(String accountId, UUID key, ObjectNode details, String correlationId) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        String id = store.nextId();
        String type = details.get("type").asText();
        store.insertChecked(id, accountId, type, details, correlationId, key.toString(), now);
        UUID eventId = UUID.randomUUID();
        store.insertOutbox(eventId, Topics.SERVICE_REQUESTS, accountId,
                event(eventId, id, accountId, details, correlationId, now));
        return store.view(accountId, id).orElseThrow();
    }

    /** service-request.requested.v1, THIN (ADR-008): ids, type, dates and flags; never an address, phone or note. */
    static String event(UUID eventId, String requestId, String accountId, JsonNode d, String correlationId, Instant at) {
        JsonNode stop = d.get("stop");
        JsonNode start = d.get("start");
        JsonNode bill = d.get("finalBill");
        ServiceRequestRequested data = new ServiceRequestRequested(
                requestId, accountId, RequestType.valueOf(d.get("type").asText()), at,
                d.path("notifyEmail").asBoolean(true), // the contract's default
                stop == null ? null : new ServiceRequestRequested.Stop(stop.get("serviceAddressId").asText(),
                        LocalDate.parse(stop.get("date").asText())),
                start == null ? null : new ServiceRequestRequested.Start(LocalDate.parse(start.get("date").asText())),
                bill == null ? null : new ServiceRequestRequested.FinalBill(Delivery.valueOf(bill.get("delivery").asText())),
                d.has("finalReading") ? FinalReading.valueOf(d.get("finalReading").asText()) : null,
                d.has("meterAccess"));
        CloudEvent<ServiceRequestRequested> e = CloudEvent.of(eventId.toString(), EventTypes.SOURCE_ACCOUNT_SERVICE,
                EventTypes.SERVICE_REQUEST_REQUESTED, requestId, at, Trace.parent(correlationId, eventId), accountId, data);
        try {
            return EVENTS.writeValueAsString(e);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("could not serialise event " + eventId);
        }
    }
}
