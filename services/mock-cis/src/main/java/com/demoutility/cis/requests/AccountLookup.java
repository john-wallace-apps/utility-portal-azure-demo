package com.demoutility.cis.requests;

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
 * The claim check (ADR-008): GET /internal/service-requests/{id} on the Account Service
 * (contracts/account-internal.openapi.yaml), with the Mock CIS client's token (audience account-internal,
 * role account.internal), over internal ingress, never APIM.
 *
 * <p>Outcomes: 200 is the request's account and details; the Account Service's OWN not-found problem is
 * {@link Refused} (dead-lettered); anything else is {@link LookupUnavailable} (retried until it works). A
 * bare 404 is a misrouted URL until proven otherwise, so it waits rather than losing the request (NIS-17
 * counsel). 401 and 403 also wait: a misconfigured identity must stall the queue, not dead-letter it.
 *
 * <p>Class 4: the response holds addresses and a phone number. It is read inside an exchange (the
 * default status handler's exceptions quote the body), never logged, and no exception carries it.
 */
@Component
public class AccountLookup {

    /** The type of account-service's own 404 for an unknown request (ServiceRequestController). */
    static final String NOT_FOUND_TYPE = "https://demoutility.example/problems/not-found";

    /** The lookup's answer: the request's account (from the Account Service) and its details, as sent. */
    public record Found(String accountId, JsonNode details) {}

    private final RestClient http;
    private final ObjectMapper json;

    public AccountLookup(@Value("${demo.account-internal.base-url}") String baseUrl,
            @Value("${demo.account-internal.token-uri}") String tokenUri,
            @Value("${demo.account-internal.client-id}") String clientId,
            @Value("${demo.account-internal.client-secret}") String clientSecret,
            @Value("${demo.account-internal.token-scope}") String scope,
            @Value("${demo.account-internal.timeout}") Duration timeout, ObjectMapper json) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("ACCOUNT_SERVICE_INTERNAL_URL is not set: refusing to start without it");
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

    public Found find(String requestId) {
        try {
            return http.get()
                    .uri("/internal/service-requests/{id}", requestId)
                    .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 200) {
                            return found(requestId, read(requestId, response.getBody()));
                        }
                        if (status == 404 && isOwnNotFound(response.getHeaders().getContentType(), response.getBody())) {
                            throw new Refused(requestId, "unknown to the Account Service");
                        }
                        throw new LookupUnavailable(requestId, "status " + status);
                    });
        } catch (Refused | LookupUnavailable e) {
            throw e;
        } catch (RuntimeException e) {
            // A timeout, a refused connection or a failed token request. The class name only: the
            // exception's message or cause may quote a response (class 4).
            throw new LookupUnavailable(requestId, e.getClass().getSimpleName());
        }
    }

    private Found found(String requestId, JsonNode body) {
        JsonNode account = body.path("accountId");
        JsonNode details = body.path("details");
        if (!account.isTextual() || !details.isObject()) {
            throw new Refused(requestId, "lookup answer lacks accountId or details");
        }
        return new Found(account.textValue(), details);
    }

    private boolean isOwnNotFound(MediaType type, InputStream body) {
        if (type == null || !MediaType.APPLICATION_PROBLEM_JSON.isCompatibleWith(type)) {
            return false;
        }
        try {
            return NOT_FOUND_TYPE.equals(json.readTree(body).path("type").asText(""));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private JsonNode read(String requestId, InputStream body) {
        try {
            JsonNode tree = json.readTree(body);
            if (tree == null || !tree.isObject()) {
                throw new Refused(requestId, "lookup answer is not a JSON object");
            }
            return tree;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new Refused(requestId, "lookup answer is unreadable"); // never the parser's message
        } catch (IOException e) {
            throw new LookupUnavailable(requestId, e.getClass().getSimpleName()); // the read broke off
        }
    }
}
