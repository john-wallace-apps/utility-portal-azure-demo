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
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * POST /internal/payments:batch with a bearer token. 5xx, timeouts and I/O errors are retried with the
 * same body (the contract makes that safe); anything else the contract does not turn into row outcomes
 * is a {@link CisRefused}. Results are matched to the rows sent by paymentId, never by position.
 */
public class CisPaymentsClient {

    private static final Logger log = LoggerFactory.getLogger(CisPaymentsClient.class);

    private final RestClient http;
    private final TokenSupplier tokens;
    private final int attempts;
    private final Duration backoff;

    public CisPaymentsClient(RestClient http, TokenSupplier tokens, int attempts, Duration backoff) {
        this.http = http;
        this.tokens = tokens;
        this.attempts = attempts;
        this.backoff = backoff;
    }

    /** One result per payment sent, keyed by paymentId. */
    public Map<String, Result> post(Batch batch) {
        for (int attempt = 1; ; attempt++) {
            try {
                BatchResult result = http.post().uri("/internal/payments:batch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.token())
                        .body(batch).retrieve().body(BatchResult.class);
                return matched(batch, result);
            } catch (HttpServerErrorException | ResourceAccessException e) {
                String what = e instanceof HttpServerErrorException h ? "status " + h.getStatusCode().value() : "I/O";
                if (attempt >= attempts) {
                    throw new CisRefused("CIS batch failed after " + attempt + " attempts (" + what + ")", e);
                }
                log.warn("run {}: CIS batch attempt {} failed ({}); resending the same body", batch.runId(), attempt, what);
                sleep(backoff.multipliedBy(attempt));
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
