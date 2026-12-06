package com.demoutility.account.requests;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A request's correlationId is the W3C trace id of its submission (account-api ServiceRequest). Until the
 * OTel agent arrives (NIS-22) this reads the trace id of a valid incoming {@code traceparent}, or makes a
 * random one; the event's {@code traceparent} carries the same trace id, so the request and its event share
 * one support reference.
 */
final class Trace {

    private static final Pattern TRACEPARENT = Pattern.compile("^00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})$");
    private static final String ZERO_TRACE = "0".repeat(32);
    private static final SecureRandom RANDOM = new SecureRandom();

    static String idFrom(String traceparent) {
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

    /** The event's traceparent: the request's trace id, a span id from the event id (stable on re-send). */
    static String parent(String traceId, UUID eventId) {
        return "00-" + traceId + "-" + eventId.toString().replace("-", "").substring(0, 16) + "-01";
    }

    private Trace() {}
}
