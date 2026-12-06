package com.demoutility.account.requests;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A request's correlationId is the W3C trace id of its submission (account-api ServiceRequest). With the OTel
 * agent (NIS-22) it is the trace id of the request's server span, which the agent continues from a valid
 * incoming {@code traceparent} or starts itself, so it is one trace behind any gateway (nginx, APIM, none).
 * Without the agent (tests, OTEL_JAVAAGENT_ENABLED=false) it reads a valid incoming {@code traceparent}, or
 * makes a random one. The event's {@code traceparent} carries the same trace id, so the request and its
 * event share one support reference and one trace.
 */
final class Trace {

    private static final Pattern TRACEPARENT = Pattern.compile("^00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})$");
    private static final String ZERO_TRACE = "0".repeat(32);
    private static final SecureRandom RANDOM = new SecureRandom();

    static String idFrom(String traceparent) {
        SpanContext current = Span.current().getSpanContext();
        if (current.isValid()) {
            return current.getTraceId();   // 32 lowercase hex, never all zeros (OTel's own rule)
        }
        if (traceparent != null) {
            Matcher m = TRACEPARENT.matcher(traceparent.trim());
            if (m.matches() && !m.group(1).equals(ZERO_TRACE) && !m.group(2).equals("0".repeat(16))) {
                return m.group(1);
            }
        }
        byte[] id = new byte[16];
        RANDOM.nextBytes(id);
        return HexFormat.of().formatHex(id);
    }

    /**
     * The event's traceparent: the request's trace id, and as parent the current span when it is in that
     * trace (a real span in Jaeger), else a span id from the event id. Stored in the outbox once, so a
     * re-send carries the same value.
     */
    static String parent(String traceId, UUID eventId) {
        SpanContext current = Span.current().getSpanContext();
        String spanId = current.isValid() && current.getTraceId().equals(traceId)
                ? current.getSpanId()
                : eventId.toString().replace("-", "").substring(0, 16);
        return "00-" + traceId + "-" + spanId + "-01";
    }

    private Trace() {}
}
