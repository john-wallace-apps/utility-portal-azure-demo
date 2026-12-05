package com.demoutility.payments.run;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A CIS that behaves like contracts/cis-internal.openapi.yaml where the processor's guards are: a real
 * ledger keyed by paymentId (POSTED once; DUPLICATE with the original run otherwise), rows committed one
 * by one, scripted failures AFTER partial commits, and original.runId returned in UPPER case so only a
 * UUID comparison recognises the processor's own run. Also a token endpoint.
 */
final class StubCis implements AutoCloseable {

    record Posting(String accountId, String amount, String runId, LocalDate postedOn) {}

    static final String TOKEN = "stub-access-token-7f3a";
    static final ObjectMapper JSON = new ObjectMapper();

    final Map<String, Posting> ledger = Collections.synchronizedMap(new LinkedHashMap<>());
    final Set<String> absentAccounts = Collections.synchronizedSet(new HashSet<>(Set.of("0000-9981-02")));
    final AtomicInteger batchCalls = new AtomicInteger();
    final AtomicInteger tokenCalls = new AtomicInteger();
    /** Commit this many rows of the next batch, then answer 500 (and keep failing while > 0 batches left). */
    volatile int failAfterRows = -1;
    volatile int failBatches = 0;
    /** Answer the next batch with this status before touching the ledger (e.g. 422, 401). */
    volatile int refuseWith = 0;
    /** With refuseWith: refuse only the batch call with this number (1-based); 0 = the next call. */
    volatile int refuseOnCall = 0;
    volatile int tokenStatus = 200;
    private final HttpServer server;

    StubCis() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", this::token);
        server.createContext("/internal/payments:batch", this::batch);
        server.start();
        // Seeded history: the payment PAY-20261204's row 877 repeats.
        ledger.put("BANK-20261203-000877",
                new Posting("0000-4410-77", "120.00", "00000000-0000-4000-8000-000000001203", LocalDate.of(2026, 12, 3)));
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void token(HttpExchange ex) throws IOException {
        tokenCalls.incrementAndGet();
        if (tokenStatus != 200) {
            send(ex, tokenStatus, "{\"error\":\"unauthorized_client\"}");
            return;
        }
        send(ex, 200, "{\"access_token\":\"" + TOKEN + "\",\"expires_in\":300,\"token_type\":\"Bearer\"}");
    }

    private void batch(HttpExchange ex) throws IOException {
        int call = batchCalls.incrementAndGet();
        if (!("Bearer " + TOKEN).equals(ex.getRequestHeaders().getFirst("Authorization"))) {
            send(ex, 401, "{\"type\":\"about:blank\",\"status\":401}");
            return;
        }
        if (refuseWith != 0 && (refuseOnCall == 0 || refuseOnCall == call)) {
            int s = refuseWith;
            refuseWith = 0;
            send(ex, s, "{\"type\":\"about:blank\",\"status\":" + s
                    + ",\"errors\":[{\"pointer\":\"/payments/0/amount\",\"message\":\"must be a two-place decimal\"}]}");
            return;
        }
        JsonNode body = JSON.readTree(ex.getRequestBody());
        for (JsonNode p : body.get("payments")) {
            // The contract's paidOn is a `format: date` STRING; an array or number is a 422 (review F2).
            if (!p.get("paidOn").isTextual() || !p.get("amount").isTextual()) {
                send(ex, 422, "{\"type\":\"about:blank\",\"status\":422,\"errors\":[{\"pointer\":\"/payments/0/paidOn\",\"message\":\"must be a date string\"}]}");
                return;
            }
        }
        String runId = body.get("runId").asText();
        ArrayNode results = JSON.createArrayNode();
        int row = 0;
        for (JsonNode p : body.get("payments")) {
            if (failBatches > 0 && row == failAfterRows) {
                failBatches--;
                send(ex, 500, "{\"type\":\"about:blank\",\"status\":500}");
                return;
            }
            row++;
            String id = p.get("paymentId").asText();
            ObjectNode r = results.addObject().put("paymentId", id);
            synchronized (ledger) {
                Posting existing = ledger.get(id);
                if (existing != null) {
                    r.put("outcome", "DUPLICATE").putNull("postedAt");
                    ObjectNode o = r.putObject("original");
                    if (existing.runId() == null) {
                        o.putNull("runId");
                    } else {
                        o.put("runId", existing.runId().toUpperCase(Locale.ROOT));
                    }
                    o.put("postedOn", existing.postedOn().toString());
                } else if (absentAccounts.contains(p.get("accountId").asText())) {
                    r.put("outcome", "ACCOUNT_NOT_FOUND").putNull("postedAt").putNull("original");
                } else {
                    ledger.put(id, new Posting(p.get("accountId").asText(), p.get("amount").asText(), runId,
                            LocalDate.of(2026, 12, 4)));
                    r.put("outcome", "POSTED").put("postedAt", Instant.parse("2026-12-04T07:06:30Z").toString())
                            .putNull("original");
                }
            }
        }
        if (failBatches > 0 && failAfterRows >= row) {
            // Every row committed, then the response is lost (a 500 after the commit).
            failBatches--;
            send(ex, 500, "{\"type\":\"about:blank\",\"status\":500}");
            return;
        }
        ObjectNode out = JSON.createObjectNode().put("runId", runId);
        out.set("results", results);
        send(ex, 200, JSON.writeValueAsString(out));
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", status == 200 ? "application/json" : "application/problem+json");
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
