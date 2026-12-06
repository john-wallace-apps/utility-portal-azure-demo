package com.demoutility.payments.cis;

import com.demoutility.payments.cis.CisPayments.Batch;
import com.demoutility.payments.cis.CisPayments.BatchResult;
import com.demoutility.payments.cis.CisPayments.Result;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * POST /internal/payments:batch. The RestClient carries service-security's ServiceTokens interceptor (the
 * bearer token, cached and renewed for the service). 5xx, timeouts and I/O errors are retried with the
 * same body (the contract makes that safe); anything else the contract does not turn into row outcomes
 * is a {@link CisRefused}. Results are matched to the rows sent by paymentId, never by position.
 */
public class CisPaymentsClient {

    private static final Logger log = LoggerFactory.getLogger(CisPaymentsClient.class);

    private final RestClient http;
    private final int attempts;
    private final Duration backoff;

    public CisPaymentsClient(RestClient http, int attempts, Duration backoff) {
        this.http = http;
        this.attempts = attempts;
        this.backoff = backoff;
    }

    /**
     * The client's JSON: dates as ISO strings ("2026-12-01"), as cis-internal's `format: date` says.
     * RestClient.builder()'s default mapper writes LocalDate as an array [2026,12,1] (review F2).
     */
    public static RestClient.Builder json(RestClient.Builder b) {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return b.messageConverters(c -> {
            c.removeIf(x -> x instanceof org.springframework.http.converter.json.MappingJackson2HttpMessageConverter);
            c.add(0, new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(mapper));
        });
    }

    /** One result per payment sent, keyed by paymentId. */
    public Map<String, Result> post(Batch batch) {
        for (int attempt = 1; ; attempt++) {
            try {
                BatchResult result = http.post().uri("/internal/payments:batch")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(batch).retrieve().body(BatchResult.class);
                return matched(batch, result);
            } catch (HttpServerErrorException | ResourceAccessException e) {
                String what = e instanceof HttpServerErrorException h ? "status " + h.getStatusCode().value() : "I/O";
                if (attempt >= attempts) {
                    // No cause attached: retrieve()'s exceptions carry the response body in their message.
                    throw new CisRefused("CIS batch failed after " + attempt + " attempts (" + what + ")");
                }
                log.warn("run {}: CIS batch attempt {} failed ({}); resending the same body", batch.runId(), attempt, what);
                sleep(backoff.multipliedBy(attempt));
            } catch (OAuth2AuthorizationException e) {
                // The token endpoint refused (bad secret, unknown client): the error code only.
                throw new CisRefused("CIS token refused: " + e.getError().getErrorCode());
            } catch (RestClientResponseException e) {
                // 4xx: a contract breach (a 422 means stage 1 missed a row) or a credential problem. The
                // problem's type and pointers only; never the body's free text or a row.
                throw new CisRefused("CIS refused the batch: status " + e.getStatusCode().value()
                        + pointers(e.getResponseBodyAsString()));
            }
        }
    }

    private static Map<String, Result> matched(Batch batch, BatchResult result) {
        List<Result> results = result == null || result.results() == null ? List.of() : result.results();
        Set<String> sent = batch.payments().stream().map(CisPayments.Payment::paymentId).collect(Collectors.toSet());
        Set<String> seen = new HashSet<>();
        for (Result r : results) {
            if (!sent.contains(r.paymentId()) || !seen.add(r.paymentId()) || r.outcome() == null) {
                throw new CisRefused("CIS batch result does not match the rows sent");
            }
        }
        if (seen.size() != sent.size()) {
            throw new CisRefused("CIS batch result has " + seen.size() + " results for " + sent.size() + " rows");
        }
        return results.stream().collect(Collectors.toMap(Result::paymentId, Function.identity()));
    }

    /** The JSON pointers a problem names (e.g. /payments/3/amount): positions, never values. */
    static String pointers(String body) {
        if (body == null) {
            return "";
        }
        var m = java.util.regex.Pattern.compile("\"(?:pointer|field)\"\\s*:\\s*\"(/[A-Za-z0-9/_-]{0,80})\"").matcher(body);
        StringBuilder sb = new StringBuilder();
        while (m.find() && sb.length() < 300) {
            sb.append(sb.length() == 0 ? " at " : ", ").append(m.group(1));
        }
        return sb.toString();
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CisRefused("interrupted while backing off");
        }
    }
}
