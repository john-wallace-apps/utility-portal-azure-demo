package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** AC #1 (scoped to the token's account), AC #3 (contract) and the summary's request half. */
class BillingReadsTest extends AccountServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String STATEMENTS_A = """
            [{"id":"ST-0000-1234-56-2026-11","statementMonth":"2026-11","periodStart":"2026-10-29","periodEnd":"2026-11-26","amount":"128.47","dueDate":"2026-12-18"}]""";
    private static final String STATEMENTS_B = """
            [{"id":"ST-0000-7777-01-2026-11","statementMonth":"2026-11","periodStart":"2026-10-29","periodEnd":"2026-11-26","amount":"12.00","dueDate":"2026-12-18"}]""";
    private static final String PAYMENTS_A = """
            [{"id":"BANK-20261202-000117","postedOn":"2026-12-02","amount":"96.20","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv","status":"POSTED"}]""";

    @AfterEach
    void clearRequests() throws Exception {
        exec("TRUNCATE account.outbox, account.activity, account.service_request_step, account.service_request CASCADE");
    }

    @Test
    void eachCustomerReadsOnlyTheirOwnAccount() throws Exception {
        stubRead(A, "statements", STATEMENTS_A);
        stubRead(B, "statements", STATEMENTS_B);

        // A request-supplied account (query) is ignored: the token decides.
        ResponseEntity<String> a = apiGet("/api/account/statements?accountId=" + B, customer(A));
        ResponseEntity<String> b = apiGet("/api/account/statements", customer(B));

        assertThat(a.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(JSON.readTree(a.getBody())).isEqualTo(JSON.readTree(STATEMENTS_A));
        assertThat(JSON.readTree(b.getBody())).isEqualTo(JSON.readTree(STATEMENTS_B));
        CIS.verify(1, getRequestedFor(urlPathEqualTo("/internal/accounts/" + A + "/statements")));
        CIS.verify(1, getRequestedFor(urlPathEqualTo("/internal/accounts/" + B + "/statements")));
    }

    @Test
    void everyReadCallsTheCisForTheTokensAccountWithTheServiceToken() {
        stubRead(A, "summary", summaryBody(A, "128.47"));
        stubRead(A, "statements", STATEMENTS_A);
        stubRead(A, "payments", PAYMENTS_A);
        stubRead(A, "service-addresses", addressesBody("SA-0001"));
        for (String read : new String[] {"summary", "statements", "payments", "service-addresses"}) {
            assertThat(apiGet("/api/account/" + read, customer(A)).getStatusCode()).as(read).isEqualTo(HttpStatus.OK);
        }
        CIS.verify(4, getRequestedFor(urlPathMatching("/internal/accounts/" + A + "/.*"))
                .withHeader("Authorization", equalTo("Bearer " + SERVICE_TOKEN)));
    }

    @Test
    void responsesConformToTheAccountApi() {
        stubRead(A, "summary", summaryBody(A, "128.47"));
        stubRead(A, "statements", STATEMENTS_A);
        stubRead(A, "payments", PAYMENTS_A);
        stubRead(A, "service-addresses", addressesBody("SA-0001", "SA-0002"));
        API.assertConforms("GET", "/account/summary", 200, apiGet("/api/account/summary", customer(A)).getBody());
        API.assertConforms("GET", "/account/statements", 200, apiGet("/api/account/statements", customer(A)).getBody());
        API.assertConforms("GET", "/account/payments", 200, apiGet("/api/account/payments", customer(A)).getBody());
        API.assertConforms("GET", "/account/service-addresses", 200, apiGet("/api/account/service-addresses", customer(A)).getBody());
    }

    @Test
    void theSummaryPassesTheBillingHalfThroughWithNoOpenRequests() throws Exception {
        stubRead(A, "summary", summaryBody(A, "128.47"));
        JsonNode s = JSON.readTree(apiGet("/api/account/summary", customer(A)).getBody());
        assertThat(s.get("amountDue").asText()).isEqualTo("128.47");
        assertThat(s.get("lastPayment").get("fileName").asText()).isEqualTo("PAY-20261202.csv");
        assertThat(s.get("openRequestCount").asInt()).isZero();
        assertThat(s.get("newestOpenRequest").isNull()).isTrue();
    }

    /** Open = not CONFIRMED or REJECTED; newest by created_at; and only the token's account counts. */
    @Test
    void theSummaryCountsOnlyTheAccountsOwnOpenRequests() throws Exception {
        insert("SR-20001", A, "START", "CONFIRMED", "2026-12-01T10:00:00Z");
        insert("SR-20002", A, "STOP", "SUBMITTED", "2026-12-02T10:00:00Z");
        insert("SR-20003", A, "MOVE", "SENT_TO_BILLING", "2026-12-03T10:00:00Z");
        insert("SR-20004", A, "START", "REJECTED", "2026-12-04T10:00:00Z");
        insert("SR-20005", B, "STOP", "CHECKED", "2026-12-05T10:00:00Z");
        insert("SR-20006", B, "MOVE", "SUBMITTED", "2026-12-05T11:00:00Z");
        insert("SR-20007", B, "START", "SUBMITTED", "2026-12-05T12:00:00Z");
        stubRead(A, "summary", summaryBody(A, "128.47"));
        stubRead(B, "summary", summaryBody(B, "12.00"));

        JsonNode a = JSON.readTree(apiGet("/api/account/summary", customer(A)).getBody());
        JsonNode b = JSON.readTree(apiGet("/api/account/summary", customer(B)).getBody());

        assertThat(a.get("openRequestCount").asInt()).isEqualTo(2);
        assertThat(a.get("newestOpenRequest").get("id").asText()).isEqualTo("SR-20003");
        assertThat(a.get("newestOpenRequest").get("type").asText()).isEqualTo("MOVE");
        assertThat(b.get("openRequestCount").asInt()).isEqualTo(3);
        assertThat(b.get("newestOpenRequest").get("id").asText()).isEqualTo("SR-20007");
    }

    private static void insert(String id, String account, String type, String status, String at) throws Exception {
        boolean rejected = status.equals("REJECTED");
        exec("""
                INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                    reject_reason_code, reject_reason_text, created_at, updated_at)
                VALUES ('%s', '%s', '%s', '%s', '{}', md5('%s'), 'k-%s', %s, %s, '%s', '%s')"""
                .formatted(id, account, type, status, id, id, rejected ? "'OTHER'" : "NULL", rejected ? "'Other.'" : "NULL", at, at));
    }
}
