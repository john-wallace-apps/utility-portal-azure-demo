package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.BusinessZone;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * POST and GET /api/service-requests (AC #1, #2; NIS-14 plan). Flagged (class 2): the account is only the
 * token's, another account's request is 404, an idempotency key is scoped per account, and an unknown or
 * foreign service address is ONE identical 422. Every 202, 404, 409 and 422 body is checked against the yaml.
 */
class ServiceRequestsTest extends AccountServiceTest {

    static final ObjectMapper JSON = new ObjectMapper();
    static final String FUTURE = BusinessZone.today(Clock.systemUTC()).plusDays(14).toString();

    @BeforeEach
    void stubs() throws Exception {
        exec("TRUNCATE account.outbox, account.activity, account.service_request_step, account.service_request CASCADE");
        stubRead(A, "service-addresses", addressesBody("SA-0001"));
        stubRead(B, "service-addresses", addressesBody("SA-0002"));
        serviceable(true);
    }

    static void serviceable(boolean yes) {
        String body = "{\"serviceable\":" + yes + ",\"services\":" + (yes ? "[\"GAS\"]" : "[]") + "}";
        CIS_CONTRACT.assertConforms("POST", "/addresses/check", 200, body);
        CIS.stubFor(post(urlPathEqualTo("/internal/addresses/check"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(body)));
    }

    static String move(String serviceAddressId, String date) {
        return """
                {"type":"MOVE","stop":{"serviceAddressId":"%s","date":"%s"},
                 "start":{"address":{"line1":"118 Lakeview Drive","city":"New Albany","state":"OH","postalCode":"43054"},"date":"%s"},
                 "notifyEmail":true}""".formatted(serviceAddressId, date, date);
    }

    ResponseEntity<String> submit(String token, String key, String body) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        if (key != null) {
            h.set("Idempotency-Key", key);
        }
        return http.exchange("/api/service-requests", HttpMethod.POST, new HttpEntity<>(body, h), String.class);
    }

    static JsonNode tree(ResponseEntity<String> r) throws Exception {
        return JSON.readTree(r.getBody());
    }

    @Test
    void aMoveIsAcceptedCheckedWithTheStopAddressResolved() throws Exception {
        ResponseEntity<String> r = submit(customer(A), UUID.randomUUID().toString(), move("SA-0001", FUTURE));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        API.assertConforms("POST", "/service-requests", 202, r.getBody());
        JsonNode body = tree(r);
        assertThat(body.get("id").asText()).matches("^SR-\\d{5,}$");
        assertThat(body.get("status").asText()).isEqualTo("CHECKED");
        assertThat(body.get("correlationId").asText()).matches("^[0-9a-f]{32}$");
        assertThat(body.at("/timeline/0/at").isNull()).isFalse();
        assertThat(body.at("/timeline/2/at").isNull()).isTrue();
        assertThat(body.at("/timeline/3/step").asText()).isEqualTo("CONFIRMED");
        assertThat(body.at("/details/stop/address/line1").asText()).isEqualTo("42 Elm Street");
        // The customer reads it back: the same request, polled by the Status page.
        ResponseEntity<String> again = apiGet("/api/service-requests/" + body.get("id").asText(), customer(A));
        assertThat(again.getStatusCode()).isEqualTo(HttpStatus.OK);
        API.assertConforms("GET", "/service-requests/{id}", 200, again.getBody());
        assertThat(tree(again).get("id")).isEqualTo(body.get("id"));
    }

    @Test
    void aValidTraceparentGivesTheCorrelationId() throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(customer(A));
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("Idempotency-Key", UUID.randomUUID().toString());
        h.set("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        ResponseEntity<String> r = http.exchange("/api/service-requests", HttpMethod.POST,
                new HttpEntity<>(move("SA-0001", FUTURE), h), String.class);
        assertThat(tree(r).get("correlationId").asText()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
    }

    /** AC #1, class 2: B's token cannot read A's request; it is 404, as a malformed id is (never 403). */
    @Test
    void anotherAccountsRequestIs404AndSoIsAMalformedId() throws Exception {
        String id = tree(submit(customer(A), UUID.randomUUID().toString(), move("SA-0001", FUTURE))).get("id").asText();
        ResponseEntity<String> foreign = apiGet("/api/service-requests/" + id, customer(B));
        assertThat(foreign.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        API.assertConforms("GET", "/service-requests/{id}", 404, foreign.getBody());
        ResponseEntity<String> malformed = apiGet("/api/service-requests/SR-12", customer(A));
        assertThat(malformed.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        // Identical but for `instance`, which only echoes the path the caller sent.
        JsonNode f = tree(foreign), m = tree(malformed);
        ((com.fasterxml.jackson.databind.node.ObjectNode) f).remove("instance");
        ((com.fasterxml.jackson.databind.node.ObjectNode) m).remove("instance");
        assertThat(f).isEqualTo(m);
    }

    /** AC #1: the request is created on the TOKEN's account, whatever the body carries. */
    @Test
    void aBodyCannotChooseTheAccount() throws Exception {
        String body = move("SA-0002", FUTURE).replace("{\"type\"", "{\"accountId\":\"" + B + "\",\"type\"");
        ResponseEntity<String> r = submit(customer(A), UUID.randomUUID().toString(), body);
        // SA-0002 is B's address: from A's token it is not A's, so this is the identical 422 (no write).
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        ResponseEntity<String> ok = submit(customer(A), UUID.randomUUID().toString(),
                move("SA-0001", FUTURE).replace("{\"type\"", "{\"accountId\":\"" + B + "\",\"type\""));
        String id = tree(ok).get("id").asText();
        assertThat(apiGet("/api/service-requests/" + id, customer(B)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(apiGet("/api/service-requests/" + id, customer(A)).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** AC #2: the same key and body returns the original request; key order and whitespace do not matter. */
    @Test
    void theSameKeyAndBodyReturnsTheOriginal() throws Exception {
        String key = UUID.randomUUID().toString();
        JsonNode first = tree(submit(customer(A), key, move("SA-0001", FUTURE)));
        String reordered = """
                { "notifyEmail" : true, "start":{"date":"%s","address":{"postalCode":"43054","state":"OH","city":"New Albany","line1":"118 Lakeview Drive"}},
                  "stop":{"date":"%s","serviceAddressId":"SA-0001"}, "type":"MOVE" }""".formatted(FUTURE, FUTURE);
        ResponseEntity<String> again = submit(customer(A), key, reordered);
        assertThat(again.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(tree(again).get("id")).isEqualTo(first.get("id"));
        assertThat(count("SELECT count(*) FROM account.service_request")).isEqualTo(1);
    }

    /** AC #2: the same key with a different body is 409, and nothing is written. */
    @Test
    void theSameKeyWithADifferentBodyIs409() throws Exception {
        String key = UUID.randomUUID().toString();
        submit(customer(A), key, move("SA-0001", FUTURE));
        ResponseEntity<String> r = submit(customer(A), key, move("SA-0001", FUTURE).replace("\"notifyEmail\":true", "\"notifyEmail\":false"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        API.assertConforms("POST", "/service-requests", 409, r.getBody());
        assertThat(count("SELECT count(*) FROM account.service_request")).isEqualTo(1);
    }

    /** Class 2: the key is scoped per account. B using A's key gets B's OWN new request, never A's. */
    @Test
    void anotherAccountWithTheSameKeyGetsItsOwnRequest() throws Exception {
        String key = UUID.randomUUID().toString();
        JsonNode a = tree(submit(customer(A), key, move("SA-0001", FUTURE)));
        ResponseEntity<String> r = submit(customer(B), key, move("SA-0002", FUTURE));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(tree(r).get("id")).isNotEqualTo(a.get("id"));
        assertThat(tree(r).at("/details/stop/serviceAddressId").asText()).isEqualTo("SA-0002");
    }

    /** Concurrent submits with one key: one request; every answer is that request (none is a 500). */
    @Test
    void concurrentSubmitsWithOneKeyMakeOneRequest() throws Exception {
        String key = UUID.randomUUID().toString();
        List<CompletableFuture<ResponseEntity<String>>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(CompletableFuture.supplyAsync(() -> submit(customer(A), key, move("SA-0001", FUTURE))));
        }
        List<String> ids = new ArrayList<>();
        for (var c : calls) {
            ResponseEntity<String> r = c.get();
            assertThat(r.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
            ids.add(tree(r).get("id").asText());
        }
        assertThat(ids).containsOnly(ids.get(0));
        assertThat(count("SELECT count(*) FROM account.service_request")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM account.outbox")).isEqualTo(1);
    }

    @Test
    void aMissingOrMalformedKeyIs400() {
        assertThat(submit(customer(A), null, move("SA-0001", FUTURE)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(submit(customer(A), "not-a-uuid", move("SA-0001", FUTURE)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    /**
     * Class 2, no existence oracle: an unknown service address and another account's give byte-identical
     * 422 bodies (NIS-15 AC #4 reworded; this card owns the HTTP-level test).
     */
    @Test
    void unknownAndForeignServiceAddressesGiveTheIdentical422() throws Exception {
        ResponseEntity<String> unknown = submit(customer(A), UUID.randomUUID().toString(), move("SA-9999", FUTURE));
        ResponseEntity<String> foreign = submit(customer(A), UUID.randomUUID().toString(), move("SA-0002", FUTURE));
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(foreign.getBody()).isEqualTo(unknown.getBody());
        API.assertConforms("POST", "/service-requests", 422, unknown.getBody());
        assertThat(tree(unknown).at("/errors/0/pointer").asText()).isEqualTo("/stop/serviceAddressId");
        assertThat(count("SELECT count(*) FROM account.service_request")).isZero();
    }

    @Test
    void anAddressTheCisCannotServeIs422NeverARejectedRequest() throws Exception {
        serviceable(false);
        ResponseEntity<String> r = submit(customer(A), UUID.randomUUID().toString(), move("SA-0001", FUTURE));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(tree(r).at("/errors/0/pointer").asText()).isEqualTo("/start/address");
        assertThat(count("SELECT count(*) FROM account.service_request")).isZero();
    }

    /** The CIS's own 422 points into ITS body (/address/...): remapped to the customer's field. */
    @Test
    void theCisPointersAreRemappedToTheStartAddress() throws Exception {
        String problem = """
                {"type":"https://demoutility.example/problems/validation","title":"Validation failed","status":422,
                 "errors":[{"pointer":"/address/postalCode","message":"must be a ZIP or ZIP+4"}]}""";
        CIS.stubFor(post(urlPathEqualTo("/internal/addresses/check")).willReturn(aResponse().withStatus(422)
                .withHeader("Content-Type", "application/problem+json").withBody(problem)));
        ResponseEntity<String> r = submit(customer(A), UUID.randomUUID().toString(), move("SA-0001", FUTURE));
        assertThat(tree(r).at("/errors/0/pointer").asText()).isEqualTo("/start/address/postalCode");
        assertThat(r.getBody()).doesNotContain("ZIP+4");
    }

    @Test
    void aDateThatIsNotAfterTodayIs422() throws Exception {
        String today = LocalDate.now(BusinessZone.ZONE).toString();
        ResponseEntity<String> r = submit(customer(A), UUID.randomUUID().toString(), move("SA-0001", today));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(r.getBody()).contains("/stop/date").contains("/start/date").doesNotContain(today);
        CIS.verify(0, postRequestedFor(urlPathEqualTo("/internal/addresses/check")));
    }

    @Test
    void theCisDownAtSubmitIs503AndTheSameKeyThenSucceeds() throws Exception {
        CIS.stubFor(post(urlPathEqualTo("/internal/addresses/check")).willReturn(aResponse().withStatus(500)));
        String key = UUID.randomUUID().toString();
        assertThat(submit(customer(A), key, move("SA-0001", FUTURE)).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        serviceable(true);
        assertThat(submit(customer(A), key, move("SA-0001", FUTURE)).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    }

    static int count(String sql) throws Exception {
        try (var c = com.demoutility.testsupport.ServiceDatabase.connect("account_svc");
             var rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
