package com.demoutility.account.cis;

import com.demoutility.security.ServiceTokens;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * The Mock CIS internal API (contracts/cis-internal.openapi.yaml), called with this service's
 * client-credentials token. Responses are read as JSON trees and passed through: the CIS shapes are
 * $refs to the account-api schemas, so they have one home and no second copy here.
 *
 * <p>Class 4: every response is read in an exchange, never through the default status handler, whose
 * exceptions carry the response body in their message. Failures carry a status number or a fixed
 * reason only. Nothing here logs.
 */
@Component
public class CisClient {

    /** The account reads this service makes; the path segment is fixed here, never from input. */
    public enum Read {
        SUMMARY("summary"), STATEMENTS("statements"), PAYMENTS("payments"), SERVICE_ADDRESSES("service-addresses");

        private final String segment;

        Read(String segment) {
            this.segment = segment;
        }
    }

    /** A CIS answer the caller relays as it is: the address check's 200 or 422. */
    public record Relayed(int status, JsonNode body) {}

    private final RestClient http;
    private final ObjectMapper json;

    public CisClient(@Value("${demo.cis.base-url}") String baseUrl, @Value("${demo.cis.token-uri}") String tokenUri,
            @Value("${demo.cis.client-id}") String clientId, @Value("${demo.cis.client-secret}") String clientSecret,
            @Value("${demo.cis.token-scope}") String scope, @Value("${demo.cis.timeout}") Duration timeout,
            ObjectMapper json) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("CIS_BASE_URL is not set: refusing to start without it");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.http = RestClient.builder()
                .baseUrl(baseUrl.trim())
                .requestFactory(factory)
                .requestInterceptor(ServiceTokens.clientCredentials(tokenUri, clientId, clientSecret, scope, timeout))
                .build();
        this.json = json;
    }

    /**
     * GET /internal/accounts/{accountId}/{read}. The account id comes only from CurrentAccount (already
     * checked against the account-id pattern) and is expanded by the URI template, which encodes it.
     */
    public JsonNode account(String accountId, Read read) {
        return http.get()
                .uri("/internal/accounts/{accountId}/{read}", accountId, read.segment)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((request, response) -> switch (response.getStatusCode().value()) {
                    case 200 -> parse(response.getBody());
                    case 404 -> throw new AccountUnknown();
                    default -> throw new CisUnavailable("status " + response.getStatusCode().value());
                });
    }

    /** POST /internal/addresses/check with the customer's body as sent: the CIS is the one home of its rules. */
    public Relayed checkAddress(String body) {
        return http.post()
                .uri("/internal/addresses/check")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                .body(body == null ? "" : body)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status != 200 && status != 422) {
                        throw new CisUnavailable("status " + status);
                    }
                    return new Relayed(status, parse(response.getBody()));
                });
    }

    private JsonNode parse(InputStream body) {
        try {
            JsonNode node = json.readTree(body);
            if (node == null || node.isMissingNode()) {
                throw new CisUnavailable("empty body");
            }
            return node;
        } catch (IOException e) {
            // The parser's message quotes the body: keep only the class.
            throw new CisUnavailable("unreadable body (" + e.getClass().getSimpleName() + ")");
        }
    }
}
