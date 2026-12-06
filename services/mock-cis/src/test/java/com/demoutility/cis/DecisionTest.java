package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.cis.workqueue.AutoConfirm;
import com.demoutility.contracts.events.EventTypes;
import com.demoutility.contracts.events.Topics;
import com.demoutility.testsupport.ContractOracle;
import com.demoutility.testsupport.EventSchemas;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Confirm, reject and auto-confirm (AC #2, #3, #6, #7, #9): each decides once, from PENDING, and writes exactly
 * one result event with its decision; every event field comes from the stored row.
 */
class DecisionTest extends WorkQueueTestBase {

    private static final ContractOracle API = ContractOracle.of("account-api.openapi.yaml");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String CLERK_TEXT = "Clerk note CLERK-MARKER-5521: gas main not at that street yet";

    @Autowired
    AutoConfirm auto;

    @AfterEach
    void autoConfirmOff() throws Exception {
        exec("UPDATE ops_setting SET value = 'false' WHERE key = 'auto_confirm'");
    }

    private ResponseEntity<String> confirm(String id) {
        return post("/api/ops/work-queue/" + id + "/confirm", ops(), null);
    }

    private ResponseEntity<String> reject(String id, String body) {
        return post("/api/ops/work-queue/" + id + "/reject", ops(), body);
    }

    private static String rejectBody(String code, String text) {
        return "{\"reasonCode\":\"" + code + "\",\"reasonText\":\"" + text + "\"}";
    }

    @Test
    void confirmPublishesOneConfirmedEventFromTheStoredRow() throws Exception {
        String id = newRequestId();
        pending(id, A);
        ResponseEntity<String> r = confirm(id);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("POST", "/ops/work-queue/{requestId}/confirm", 200, r.getBody());
        JsonNode item = JSON.readTree(r.getBody());
        assertThat(item.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(item.get("decidedBy").asText()).isEqualTo("CLERK");
        assertThat(item.get("cisOrderNumber").asText()).isEqualTo("CIS-8" + id.substring(3));
        assertThat(item.get("details").has("traceparent")).as("the trace is never served").isFalse();

        assertThat(outboxRows(id)).isEqualTo(1);
        String event = outboxPayload(id);
        EventSchemas.assertValid("service-request.confirmed.v1", event);
        JsonNode e = JSON.readTree(event);
        assertThat(e.get("type").asText()).isEqualTo(EventTypes.SERVICE_REQUEST_CONFIRMED);
        assertThat(e.get("accountid").asText()).isEqualTo(A);
        assertThat(e.at("/data/accountId").asText()).isEqualTo(A);
        assertThat(e.at("/data/notifyEmail").asBoolean(true)).as("the stored row's notifyEmail").isFalse();
        assertThat(e.at("/data/confirmedBy").asText()).isEqualTo("CLERK");
        // The customer's trace continues; the span is the event's own.
        assertThat(e.get("traceparent").asText()).startsWith("00-11111111111111111111111111111111-");
    }

    /** The relay publishes the result on service-request-results, keyed by account. */
    @Test
    void theRelayPublishesTheResult() throws Exception {
        String id = newRequestId();
        pending(id, A);
        confirm(id);
        relay.drain();
        await("the published result", Duration.ofSeconds(15),
                () -> !records(Topics.SERVICE_REQUEST_RESULTS, id).isEmpty());
        assertThat(records(Topics.SERVICE_REQUEST_RESULTS, id).get(0).key()).isEqualTo(A);
    }

    /** AC #2: a confirm retried (the clerk double-clicks) is 409 and publishes nothing more. */
    @Test
    void aSecondConfirmIs409AndPublishesNothing() throws Exception {
        String id = newRequestId();
        pending(id, A);
        confirm(id);
        ResponseEntity<String> again = confirm(id);
        assertThat(again.getStatusCode().value()).isEqualTo(409);
        assertThat(again.getBody()).contains("already-decided");
        assertThat(outboxRows(id)).isEqualTo(1);
    }

    /** AC #7: the loser of a confirm/reject race publishes nothing. These fail if the PENDING guard is deleted. */
    @Test
    void confirmThenRejectIsOneEvent() throws Exception {
        String id = newRequestId();
        pending(id, A);
        confirm(id);
        assertThat(reject(id, rejectBody("OTHER", "x")).getStatusCode().value()).isEqualTo(409);
        assertThat(outboxRows(id)).isEqualTo(1);
        assertThat(item(id, "status")).isEqualTo("CONFIRMED");
        assertThat(item(id, "reason_code")).isNull();
    }

    @Test
    void rejectThenConfirmIsOneEvent() throws Exception {
        String id = newRequestId();
        pending(id, A);
        assertThat(reject(id, rejectBody("OTHER", "x")).getStatusCode().value()).isEqualTo(200);
        assertThat(confirm(id).getStatusCode().value()).isEqualTo(409);
        assertThat(outboxRows(id)).isEqualTo(1);
        assertThat(item(id, "status")).isEqualTo("REJECTED");
        assertThat(item(id, "cis_order_number")).isNull();
    }

    @Test
    void autoConfirmThenAClerkRejectIsOneEvent() throws Exception {
        String id = newRequestId();
        pending(id, A);
        put("{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":0}");
        auto.tick();
        assertThat(item(id, "decided_by")).isEqualTo("AUTO");
        assertThat(reject(id, rejectBody("OTHER", "x")).getStatusCode().value()).isEqualTo(409);
        assertThat(outboxRows(id)).isEqualTo(1);
        assertThat(JSON.readTree(outboxPayload(id)).at("/data/confirmedBy").asText()).isEqualTo("AUTO");
    }

    /** AC #6 and #9: the event carries the canned text for its code; the clerk's text stays in the work item. */
    @Test
    void rejectKeepsTheClerksTextOutOfTheEvent() throws Exception {
        String id = newRequestId();
        pending(id, A);
        ResponseEntity<String> r = reject(id, rejectBody("ADDRESS_NOT_SERVICEABLE", CLERK_TEXT));
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("POST", "/ops/work-queue/{requestId}/reject", 200, r.getBody());
        JsonNode item = JSON.readTree(r.getBody());
        assertThat(item.at("/rejection/reasonCode").asText()).isEqualTo("ADDRESS_NOT_SERVICEABLE");
        assertThat(item.at("/rejection/reasonText").asText()).as("ops sees the clerk's words").isEqualTo(CLERK_TEXT);

        String event = outboxPayload(id);
        EventSchemas.assertValid("service-request.rejected.v1", event);
        assertThat(event).doesNotContain("CLERK-MARKER-5521");
        assertThat(JSON.readTree(event).at("/data/reasonText").asText())
                .isEqualTo("We don't provide gas service at that address.");
    }

    @Test
    void anUnknownItemIs404() {
        assertThat(confirm("SR-00000001").getStatusCode().value()).isEqualTo(404);
        assertThat(reject("SR-00000001", rejectBody("OTHER", "x")).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void anInvalidRejectIs422AndDecidesNothing() throws Exception {
        String id = newRequestId();
        pending(id, A);
        String longText = "y".repeat(501);
        for (String body : new String[] {"{}", rejectBody("NOT_A_CODE", "x"), rejectBody("OTHER", "  "),
                rejectBody("OTHER", longText), "[]", "{\"reasonCode\":1,\"reasonText\":2}"}) {
            ResponseEntity<String> r = reject(id, body);
            assertThat(r.getStatusCode().value()).as(body).isEqualTo(422);
            assertThat(r.getBody()).doesNotContain("yyyy");
        }
        assertThat(item(id, "status")).isEqualTo("PENDING");
        assertThat(outboxRows(id)).isZero();
    }

    /** AC #3: off, nothing is confirmed; on, only items older than the delay. */
    @Test
    void autoConfirmActsOnlyWhenOnAndAfterTheDelay() throws Exception {
        String id = newRequestId();
        pending(id, A); // received a minute ago

        put("{\"autoConfirm\":false,\"autoConfirmDelaySeconds\":0}");
        auto.tick();
        assertThat(item(id, "status")).isEqualTo("PENDING");

        put("{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":600}");
        auto.tick();
        assertThat(item(id, "status")).as("not yet ten minutes").isEqualTo("PENDING");

        put("{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":30}");
        auto.tick();
        assertThat(item(id, "status")).isEqualTo("CONFIRMED");
        assertThat(item(id, "decided_by")).isEqualTo("AUTO");
    }

    @Test
    void aMissingSwitchIsOff() throws Exception {
        String id = newRequestId();
        pending(id, A);
        exec("DELETE FROM ops_setting WHERE key = 'auto_confirm'");
        try {
            auto.tick();
            assertThat(item(id, "status")).isEqualTo("PENDING");
            ResponseEntity<String> s = get("/api/ops/settings", ops());
            assertThat(s.getBody()).contains("\"autoConfirm\":false");
        } finally {
            exec("INSERT INTO ops_setting (key, value) VALUES ('auto_confirm', 'false') ON CONFLICT DO NOTHING");
        }
    }

    @Test
    void settingsRoundTripAndRejectBadValues() {
        ResponseEntity<String> r = put("{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":45}");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("PUT", "/ops/settings", 200, r.getBody());
        ResponseEntity<String> g = get("/api/ops/settings", ops());
        API.assertConforms("GET", "/ops/settings", 200, g.getBody());
        assertThat(g.getBody()).contains("\"autoConfirm\":true").contains("\"autoConfirmDelaySeconds\":45");
        for (String bad : new String[] {"{}", "{\"autoConfirm\":\"yes\",\"autoConfirmDelaySeconds\":5}",
                "{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":601}", "{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":-1}",
                "{\"autoConfirm\":true,\"autoConfirmDelaySeconds\":1.5}"}) {
            assertThat(put(bad).getStatusCode().value()).as(bad).isEqualTo(422);
        }
        assertThat(get("/api/ops/settings", ops()).getBody()).contains("\"autoConfirmDelaySeconds\":45");
    }

    @Test
    void theQueueListsPendingItemsOldestFirst() throws Exception {
        String older = newRequestId();
        String newer = newRequestId();
        pending(older, A);
        exec("UPDATE work_item SET received_at = now() - interval '2 days' WHERE request_id = '" + older + "'");
        pending(newer, B);
        ResponseEntity<String> r = get("/api/ops/work-queue?limit=50", ops());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("GET", "/ops/work-queue", 200, r.getBody());
        assertThat(r.getBody().indexOf(older)).isLessThan(r.getBody().indexOf(newer)).isNotNegative();
        assertThat(get("/api/ops/work-queue?status=CONFIRMED", ops()).getBody()).doesNotContain(older);
        assertThat(get("/api/ops/work-queue?status=NOPE", ops()).getStatusCode().value()).isEqualTo(400);
    }

    private ResponseEntity<String> put(String body) {
        return exchange(HttpMethod.PUT, "/api/ops/settings", ops(), body);
    }
}
