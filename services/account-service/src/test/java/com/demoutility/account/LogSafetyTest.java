package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.ResponseEntity;

/**
 * Class 4: customer data in a CIS response (any status, parseable or not), and the address a customer
 * submits, never reach a log line, and never reach a problem this service writes itself.
 */
@ExtendWith(OutputCaptureExtension.class)
class LogSafetyTest extends AccountServiceTest {

    private static final String MARKER = "MARKER-4412-ELM";

    @Test
    void customerDataNeverReachesLogs(CapturedOutput output) {
        List<ResponseEntity<String>> ours = new ArrayList<>();
        String summary = "/internal/accounts/" + A + "/summary";

        CIS.stubFor(get(urlPathEqualTo(summary)).willReturn(aResponse().withStatus(500).withBody("{\"name\":\"" + MARKER + "\"}")));
        ours.add(apiGet("/api/account/summary", customer(A)));
        CIS.stubFor(get(urlPathEqualTo(summary)).willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("{\"line1\":\"" + MARKER + "\", oops")));
        ours.add(apiGet("/api/account/summary", customer(A)));
        CIS.stubFor(get(urlPathEqualTo(summary)).willReturn(aResponse().withStatus(404).withBody(MARKER)));
        ours.add(apiGet("/api/account/summary", customer(A)));
        CIS.stubFor(get(urlPathEqualTo(summary)).willReturn(aResponse().withStatus(400).withBody(MARKER)));
        ours.add(apiGet("/api/account/summary", customer(A)));

        // A successful read with customer data in it.
        stubRead(A, "service-addresses", addressesBody("SA-0001").replace("42 Elm Street", MARKER));
        apiGet("/api/account/service-addresses", customer(A));

        // The address check: the customer's address out, a 422 carrying it back, then a CIS failure.
        String body = "{\"address\":{\"line1\":\"" + MARKER + "\",\"city\":\"X\",\"state\":\"OH\",\"postalCode\":\"43215\"}}";
        CIS.stubFor(post(urlPathEqualTo("/internal/addresses/check")).willReturn(aResponse().withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"type\":\"about:blank\",\"title\":\"x\",\"status\":422,\"errors\":[{\"pointer\":\"/address/line1\",\"message\":\"" + MARKER + "\"}]}")));
        apiPost("/api/addresses/check", customer(A), body);
        CIS.stubFor(post(urlPathEqualTo("/internal/addresses/check")).willReturn(aResponse().withStatus(502).withBody(MARKER)));
        ours.add(apiPost("/api/addresses/check", customer(A), body));
        apiPost("/api/addresses/check", customer(A), "{\"address\":\"" + MARKER + "\" broken");

        assertThat(output.getAll()).doesNotContain(MARKER);
        assertThat(output.getAll()).contains("CIS unavailable");
        for (ResponseEntity<String> r : ours) {
            assertThat(r.getBody()).doesNotContain(MARKER);
        }
    }
}
