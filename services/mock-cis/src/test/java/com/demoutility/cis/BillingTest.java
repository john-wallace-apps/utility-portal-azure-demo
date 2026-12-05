package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * The reads and the address check against the seed (its pinned values), every 200 checked against
 * cis-internal.openapi.yaml. Batch tests never post to the demo account, so its numbers stay pinned.
 */
class BillingTest extends MockCisTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DEMO = "/internal/accounts/0000-1234-56";

    private JsonNode ok(String path, String contractPath) throws Exception {
        ResponseEntity<String> r = get(path, service());
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        CONTRACT.assertConforms("GET", contractPath, 200, r.getBody());
        return JSON.readTree(r.getBody());
    }

    /** AC #4: the running ledger, 347.64 billed - 219.17 paid. */
    @Test
    void theDemoSummaryIsTheRunningLedger() throws Exception {
        JsonNode s = ok(DEMO + "/summary", "/accounts/{accountId}/summary");
        assertThat(s.get("amountDue").asText()).isEqualTo("128.47");
        assertThat(s.get("dueDate").asText()).isEqualTo("2026-12-18");
        assertThat(s.at("/serviceAddress/line1").asText()).isEqualTo("42 Elm Street");
        assertThat(s.at("/service/status").asText()).isEqualTo("ACTIVE");
        assertThat(s.at("/lastPayment/amount").asText()).isEqualTo("96.20");
        assertThat(s.at("/lastPayment/postedOn").asText()).isEqualTo("2026-12-02");
        assertThat(s.at("/lastPayment/fileName").asText()).isEqualTo("PAY-20261202.csv");
    }

    @Test
    void statementsAreNewestFirst() throws Exception {
        JsonNode s = ok(DEMO + "/statements", "/accounts/{accountId}/statements");
        assertThat(s).hasSize(4);
        assertThat(s.get(0).get("id").asText()).isEqualTo("ST-0000-1234-56-2026-11");
        assertThat(s.get(0).get("amount").asText()).isEqualTo("128.47");
        assertThat(s.get(3).get("statementMonth").asText()).isEqualTo("2026-08");
    }

    /** postedOn is the New York business date of posting, not paid_on (2026-10-02 02:07 EDT). */
    @Test
    void paymentsAreNewestFirstWithTheBusinessDate() throws Exception {
        JsonNode p = ok(DEMO + "/payments", "/accounts/{accountId}/payments");
        assertThat(p).hasSize(3);
        assertThat(p.get(0).get("id").asText()).isEqualTo("BANK-20261202-000117");
        assertThat(p.get(2).get("postedOn").asText()).isEqualTo("2026-10-02");
        assertThat(p.get(2).get("amount").asText()).isEqualTo("58.12");
    }

    @Test
    void serviceAddressesAndContact() throws Exception {
        JsonNode a = ok(DEMO + "/service-addresses", "/accounts/{accountId}/service-addresses");
        assertThat(a.get(0).get("id").asText()).isEqualTo("SA-0001");
        assertThat(a.get(0).has("line2")).isFalse();
        JsonNode c = ok(DEMO + "/contact", "/accounts/{accountId}/contact");
        assertThat(c.get("givenName").asText()).isEqualTo("Jordan");
    }

    @Test
    void anUnknownOrMalformedAccountIs404OnEveryRead() {
        for (String account : new String[] {"0000-9981-02", "not-an-id", "0000-1234-5"}) {
            for (String read : new String[] {"summary", "statements", "payments", "service-addresses", "contact"}) {
                assertThat(get("/internal/accounts/" + account + "/" + read, service()).getStatusCode())
                        .as("%s %s", account, read).isEqualTo(HttpStatus.NOT_FOUND);
            }
        }
    }

    @Test
    void anAddressInAServedAreaIsServiceable() throws Exception {
        ResponseEntity<String> r = post("/internal/addresses/check", service(),
                "{\"address\":{\"line1\":\"1 Test Way\",\"city\":\"Columbus\",\"state\":\"OH\",\"postalCode\":\"43215-1234\"}}");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        CONTRACT.assertConforms("POST", "/addresses/check", 200, r.getBody());
        assertThat(JSON.readTree(r.getBody()).get("services").toString()).isEqualTo("[\"GAS\"]");
    }

    @Test
    void anAddressOutsideIsNotServiceableWithAnEmptyList() throws Exception {
        ResponseEntity<String> r = post("/internal/addresses/check", service(),
                "{\"address\":{\"line1\":\"1 Test Way\",\"city\":\"Elsewhere\",\"state\":\"OH\",\"postalCode\":\"99999\"}}");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).isEqualTo("{\"serviceable\":false,\"services\":[]}");
    }

    @Test
    void anInvalidAddressIs422WithPointers() throws Exception {
        ResponseEntity<String> r = post("/internal/addresses/check", service(),
                "{\"address\":{\"line1\":\"\",\"city\":\"Columbus\",\"state\":\"Ohio\",\"postalCode\":\"43215\"}}");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        CONTRACT.assertConforms("POST", "/addresses/check", 422, r.getBody());
        assertThat(JSON.readTree(r.getBody()).get("errors").findValuesAsText("pointer"))
                .containsExactlyInAnyOrder("/address/line1", "/address/state");
    }
}
