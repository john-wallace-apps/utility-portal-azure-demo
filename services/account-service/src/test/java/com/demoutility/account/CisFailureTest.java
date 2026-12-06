package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
/** AC #2: the CIS failing in any way is a 503 problem the portal can show, never a stack trace. */
class CisFailureTest extends AccountServiceTest {

    private static final String SUMMARY_PATH = "/internal/accounts/" + A + "/summary";

    private static void cisAnswers(com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder answer) {
        CIS.stubFor(get(urlPathEqualTo(SUMMARY_PATH)).willReturn(answer));
    }

    private void assertUnavailable() {
        ResponseEntity<String> r = apiGet("/api/account/summary", customer(A));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
        assertThat(r.getBody()).contains("\"status\":503").contains("Try again shortly").doesNotContain("Exception").doesNotContain("at com.");
        // Not a listed status for this operation, so checked against the contract's Problem schema directly.
        API.assertConforms("GET", "/account/summary", 403, r.getBody());
    }

    @Test
    void aCis500Is503() {
        cisAnswers(aResponse().withStatus(500).withBody("{\"detail\":\"boom\"}"));
        assertUnavailable();
    }

    @Test
    void aSlowCisIs503() {
        cisAnswers(aResponse().withFixedDelay(2500).withHeader("Content-Type", "application/json").withBody(summaryBody(A, "1.00")));
        assertUnavailable();
    }

    @Test
    void aDroppedConnectionIs503() {
        cisAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        assertUnavailable();
    }

    @Test
    void anUnparseable200Is503() {
        cisAnswers(aResponse().withHeader("Content-Type", "application/json").withBody("{not json"));
        assertUnavailable();
    }

    /** A refused client secret is logged as the token endpoint's status (never its body), so an operator can tell it from an outage. */
    @Test
    void aRefusedClientIs503AndLogsTheErrorCode(org.springframework.boot.test.system.CapturedOutput output) {
        CIS.stubFor(post(urlPathEqualTo("/token")).willReturn(aResponse().withStatus(401)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_client\"}")));
        cisAnswers(aResponse().withStatus(401));
        apiGet("/api/account/summary", customer(A)); // drops any cached token
        stubRead(A, "summary", summaryBody(A, "1.00"));
        assertUnavailable();
        assertThat(output.getAll()).contains("CIS unavailable: token endpoint status 401").doesNotContain("invalid_client");
    }

    @Test
    void aFailingTokenEndpointIs503() {
        CIS.stubFor(post(urlPathEqualTo("/token")).willReturn(aResponse().withStatus(500)));
        stubRead(A, "summary", summaryBody(A, "1.00"));
        // A cached token from an earlier test would skip the endpoint: drop it with a CIS 401 first.
        cisAnswers(aResponse().withStatus(401));
        apiGet("/api/account/summary", customer(A));
        stubRead(A, "summary", summaryBody(A, "1.00"));
        assertUnavailable();
    }

    /** Our service token refused: 503, the cached token is dropped, and the next call fetches a new one. */
    @Test
    void aCis401Is503AndTheNextCallRecoversWithAFreshToken() {
        cisAnswers(aResponse().withStatus(401));
        assertUnavailable();
        CIS.resetRequests();

        stubRead(A, "summary", summaryBody(A, "1.00"));
        assertThat(apiGet("/api/account/summary", customer(A)).getStatusCode()).isEqualTo(HttpStatus.OK);
        CIS.verify(1, postRequestedFor(urlPathEqualTo("/token")));
    }

    /** The way out: once the CIS is back, the same request works without a restart. */
    @Test
    void theCisComingBackRecovers() {
        cisAnswers(aResponse().withStatus(503));
        assertUnavailable();
        stubRead(A, "summary", summaryBody(A, "1.00"));
        assertThat(apiGet("/api/account/summary", customer(A)).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** The identity provider names an account the CIS does not hold: the contract's 403. */
    @Test
    void anAccountTheCisDoesNotHoldIs403() {
        cisAnswers(aResponse().withStatus(404).withHeader("Content-Type", "application/problem+json")
                .withBody("{\"type\":\"about:blank\",\"title\":\"Not Found\",\"status\":404}"));
        ResponseEntity<String> r = apiGet("/api/account/summary", customer(A));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        API.assertConforms("GET", "/account/summary", 403, r.getBody());
    }
}
