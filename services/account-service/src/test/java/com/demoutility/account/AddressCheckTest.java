package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** POST /api/addresses/check is forwarded to the CIS as sent; its 200 and 422 are relayed (AC #3). */
class AddressCheckTest extends AccountServiceTest {

    private static final String CHECK = "/internal/addresses/check";
    private static final String BODY = "{\"address\":{\"line1\":\"118 Lakeview Drive\",\"city\":\"New Albany\",\"state\":\"OH\",\"postalCode\":\"43054\"}}";
    private static final String INVALID = """
            {"type":"about:blank","title":"Unprocessable Entity","status":422,"detail":"The request is not valid.","instance":"/internal/addresses/check",
             "errors":[{"pointer":"/address/postalCode","message":"must match \\"^\\\\d{5}(-\\\\d{4})?$\\""}]}""";

    private static void cisAnswers(int status, String contentType, String body) {
        if (status == 200 || status == 422) {
            CIS_CONTRACT.assertConforms("POST", "/addresses/check", status, body);
        }
        CIS.stubFor(post(urlPathEqualTo(CHECK)).willReturn(aResponse().withStatus(status).withHeader("Content-Type", contentType)
                .withHeader("X-Cis-Internal", "do-not-relay").withBody(body)));
    }

    @Test
    void aServiceableAnswerIsRelayedAndTheBodyForwardedAsSent() {
        cisAnswers(200, "application/json", "{\"serviceable\":true,\"services\":[\"GAS\"]}");
        ResponseEntity<String> r = apiPost("/api/addresses/check", customer(A), BODY);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getHeaders().containsKey("X-Cis-Internal")).isFalse();
        API.assertConforms("POST", "/addresses/check", 200, r.getBody());
        CIS.verify(1, postRequestedFor(urlPathEqualTo(CHECK)).withRequestBody(equalToJson(BODY)));
    }

    @Test
    void notServiceableIsA200() {
        cisAnswers(200, "application/json", "{\"serviceable\":false,\"services\":[]}");
        ResponseEntity<String> r = apiPost("/api/addresses/check", customer(A), BODY);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).contains("\"serviceable\":false");
    }

    @Test
    void theCisValidationProblemIsRelayedAsA422Problem() {
        cisAnswers(422, "application/problem+json", INVALID);
        ResponseEntity<String> r = apiPost("/api/addresses/check", customer(A), "{\"address\":{\"postalCode\":\"x\"}}");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
        assertThat(r.getBody()).contains("/address/postalCode").doesNotContain("/internal").doesNotContain("instance");
        API.assertConforms("POST", "/addresses/check", 422, r.getBody());
    }

    @Test
    void anEmptyBodyIsForwardedForTheCisToRefuse() {
        cisAnswers(422, "application/problem+json", INVALID);
        assertThat(apiPost("/api/addresses/check", customer(A), null).getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void anyOtherCisAnswerIs503() {
        cisAnswers(400, "application/problem+json", "{\"type\":\"about:blank\",\"title\":\"Bad Request\",\"status\":400}");
        assertThat(apiPost("/api/addresses/check", customer(A), BODY).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
