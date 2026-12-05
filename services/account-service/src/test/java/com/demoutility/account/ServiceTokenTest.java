package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** The CIS token is fetched for the SERVICE (client credentials) and reused across customers. */
class ServiceTokenTest extends AccountServiceTest {

    @Test
    void oneTokenServesEveryCustomer() {
        // Drop any token cached by an earlier test: a CIS 401 removes it (ServiceTokens' failure handler).
        CIS.stubFor(get(urlPathEqualTo("/internal/accounts/" + A + "/summary")).willReturn(aResponse().withStatus(401)));
        apiGet("/api/account/summary", customer(A));
        CIS.resetRequests();

        stubRead(A, "summary", summaryBody(A, "1.00"));
        stubRead(B, "summary", summaryBody(B, "2.00"));
        assertThat(apiGet("/api/account/summary", customer(A)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(apiGet("/api/account/summary", customer(B)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(apiGet("/api/account/summary", customer(A)).getStatusCode()).isEqualTo(HttpStatus.OK);

        CIS.verify(1, postRequestedFor(urlPathEqualTo("/token"))
                .withRequestBody(containing("grant_type=client_credentials"))
                .withRequestBody(containing("client_id=account-service")));
    }
}
