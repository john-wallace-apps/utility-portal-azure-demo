package com.demoutility.cis;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.Topics;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.time.Duration;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

/**
 * service-request.requested.v1 → cis.work_item (AC #4, #5, #8), through a real broker, with the lookup
 * stubbed. The retry steps are shortened for tests (200, 400, 800 ms; production 1 s, 10 s, 60 s).
 */
class RequestConsumerTest extends WorkQueueTestBase {

    private static final String DLT = Topics.deadLetter(Topics.SERVICE_REQUESTS);

    @Test
    void aRequestedEventBecomesOnePendingItemWithTheLookedUpDetails() {
        String id = newRequestId();
        stubFound(id, A);
        publish(A, requested(UUID.randomUUID().toString(), A, A, id, false));
        awaitItem(id);
        assertThat(item(id, "status")).isEqualTo("PENDING");
        assertThat(item(id, "account_id")).isEqualTo(A);
        assertThat(item(id, "payload->'stop'->'address'->>'line1'")).isEqualTo("42 Elm Street");
        // notifyEmail is the EVENT's (the details lack it here); the unknown "futureField" was ignored (AC #8).
        assertThat(item(id, "payload->>'notifyEmail'")).isEqualTo("false");
        assertThat(item(id, "submitted_at AT TIME ZONE 'UTC'")).startsWith("2026-12-06 13:59:58");
        // The lookup went with the Mock CIS client's token.
        ACCOUNT.verify(getRequestedFor(urlPathEqualTo("/internal/service-requests/" + id))
                .withHeader("Authorization", WireMock.equalTo("Bearer " + LOOKUP_TOKEN)));
    }

    /** AC #4: a relay re-send (same event id) and a second event for the same request both change nothing. */
    @Test
    void duplicateDeliveryCreatesOneItem() throws Exception {
        String id = newRequestId();
        stubFound(id, A);
        String eventId = UUID.randomUUID().toString();
        publish(A, requested(eventId, A, A, id, true));
        publish(A, requested(eventId, A, A, id, true));
        publish(A, requested(UUID.randomUUID().toString(), A, A, id, true));
        String marker = newRequestId();
        stubFound(marker, A);
        publish(A, requested(marker, A)); // same key, so it is consumed after the three above
        awaitItem(marker);
        assertThat(sql("SELECT count(*) FROM work_item WHERE request_id = '" + id + "'")).isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM processed_event WHERE event_id = '" + eventId + "'")).isEqualTo("1");
        assertThat(lookups(id)).as("the re-send is skipped before the lookup").isEqualTo(2);
        // The second event for the same request met the request-id conflict quietly, not as a failure.
        assertNoDeadLetter(id);
    }

    /** AC #5 and #7: a lookup that is down is retried, never dead-lettered, and goes through once it answers. */
    @Test
    void aLookupThatIsDownIsRetriedUntilItAnswers() {
        String id = newRequestId();
        stubLookup(id, json(503, "{\"oops\":true}"));
        publish(A, requested(id, A));
        // Well past the 3 attempts a poison record gets: still no dead letter, still no item.
        await("five lookups", Duration.ofSeconds(15), () -> lookups(id) >= 5);
        assertNoDeadLetter(id);
        assertThat(item(id, "status")).isNull();
        stubFound(id, A);
        awaitItem(id);
        assertNoDeadLetter(id);
    }

    @Test
    void aTimeoutIsRetried() {
        String id = newRequestId();
        stubLookup(id, json(200, lookupBody(id, A, "42 Elm Street")).withFixedDelay(1500)); // the timeout is 1 s
        publish(A, requested(id, A));
        await("three lookups", Duration.ofSeconds(15), () -> lookups(id) >= 3);
        assertNoDeadLetter(id);
        stubFound(id, A);
        awaitItem(id);
    }

    /** A bare 404 (a misrouted URL, not account-service's own answer) waits instead of losing the request. */
    @Test
    void aBare404IsRetriedNotDeadLettered() {
        String id = newRequestId();
        stubLookup(id, aResponse().withStatus(404).withHeader("Content-Type", "text/html").withBody("<h1>Not Found</h1>"));
        publish(A, requested(id, A));
        await("five lookups", Duration.ofSeconds(15), () -> lookups(id) >= 5);
        assertNoDeadLetter(id);
        stubFound(id, A);
        awaitItem(id);
    }

    @Test
    void aForbiddenLookupIsRetried() {
        String id = newRequestId();
        stubLookup(id, aResponse().withStatus(403));
        publish(A, requested(id, A));
        await("five lookups", Duration.ofSeconds(15), () -> lookups(id) >= 5);
        assertNoDeadLetter(id);
        stubFound(id, A);
        awaitItem(id);
    }

    @Test
    void aFailedTokenRequestIsRetried() {
        String id = newRequestId();
        // A 401 drops the cached token, so the next lookup must fetch one, and the token endpoint is down.
        ACCOUNT.stubFor(WireMock.post(urlPathEqualTo("/token")).willReturn(aResponse().withStatus(500)));
        stubLookup(id, aResponse().withStatus(401));
        publish(A, requested(id, A));
        await("three token requests", Duration.ofSeconds(15),
                () -> ACCOUNT.findAll(WireMock.postRequestedFor(urlPathEqualTo("/token"))).size() >= 3);
        assertNoDeadLetter(id);
        assertThat(item(id, "status")).isNull();
        resetAccountService(); // the token endpoint is back
        stubFound(id, A);
        awaitItem(id);
    }

    /** AC #5: account-service's own not-found is poison: 3 attempts, then service-requests.dlt. */
    @Test
    void anUnknownRequestIsDeadLetteredAfterThreeAttempts() {
        String id = newRequestId();
        stubLookup(id, ownNotFound());
        publish(A, requested(id, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        assertThat(lookups(id)).isEqualTo(3);
        assertThat(item(id, "status")).isNull();
    }

    /**
     * A record that turns from "dependency down" to "unknown" gets its 3 attempts and reaches the DLT, instead of
     * keeping the transient back-off forever and stalling the partition (resetStateOnExceptionChange).
     */
    @Test
    void aLookupThatComesBackAndSaysUnknownIsDeadLettered() {
        String id = newRequestId();
        stubLookup(id, json(503, "{}"));
        publish(A, requested(id, A));
        await("two lookups", Duration.ofSeconds(15), () -> lookups(id) >= 2);
        assertNoDeadLetter(id);
        stubLookup(id, ownNotFound());
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        assertThat(item(id, "status")).isNull();
    }

    /** AC #5: the lookup's account must be the event's; another account's request is never queued. */
    @Test
    void anAccountMismatchIsDeadLettered() {
        String id = newRequestId();
        stubFound(id, B);
        publish(A, requested(id, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        assertThat(item(id, "status")).isNull();
    }

    /** NIS-58: a requestId outside the contract's pattern is refused before any lookup (else a bare 404 retries forever). */
    @Test
    void aMalformedRequestIdIsDeadLetteredWithoutALookup() {
        String eventId = UUID.randomUUID().toString();
        publish(A, requested(eventId, A, A, "", true));
        publish(A, requested(UUID.randomUUID().toString(), A, A, "SR-12", true));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, eventId).isEmpty());
        await("the second dead letter", Duration.ofSeconds(15), () -> !records(DLT, "\"SR-12\"").isEmpty());
        assertThat(ACCOUNT.findAll(getRequestedFor(WireMock.urlPathMatching("/internal/service-requests.*")))
                .stream().filter(r -> r.getUrl().endsWith("/") || r.getUrl().endsWith("SR-12")).count()).isZero();
    }

    /** AC #6: EventGuards.requireAccountMatch, before any lookup. */
    @Test
    void anEnvelopeDataMismatchIsDeadLetteredWithoutALookup() {
        String id = newRequestId();
        stubFound(id, A);
        publish(A, requested(UUID.randomUUID().toString(), A, B, id, true));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        assertThat(lookups(id)).isZero();
        assertThat(item(id, "status")).isNull();
    }

    /** Class 4: the dead-letter record names the cause's class (why it failed), never a message or a stack. */
    @Test
    void deadLettersCarryNoExceptionText() {
        String id = newRequestId();
        stubLookup(id, ownNotFound());
        publish(A, requested(id, A));
        await("the dead letter", Duration.ofSeconds(15), () -> !records(DLT, id).isEmpty());
        ConsumerRecord<String, String> dead = records(DLT, id).get(0);
        assertThat(dead.headers().lastHeader("kafka_dlt-exception-fqcn")).isNotNull();
        assertThat(dead.headers().lastHeader("kafka_dlt-exception-message")).isNull();
        assertThat(dead.headers().lastHeader("kafka_dlt-exception-stacktrace")).isNull();
        assertThat(new String(dead.headers().lastHeader("kafka_dlt-exception-cause-fqcn").value(),
                java.nio.charset.StandardCharsets.UTF_8)).isEqualTo("com.demoutility.cis.requests.Refused");
    }
}
