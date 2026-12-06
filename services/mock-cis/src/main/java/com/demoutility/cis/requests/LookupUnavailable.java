package com.demoutility.cis.requests;

/**
 * The Account Service could not answer the lookup now: a 5xx, a timeout, a refused connection, a 401 or
 * 403, a 404 that is not its own "not found" (a misrouted URL), or a failed token request. Not a bad
 * record, so it is retried 1 s, 10 s, 60 s and then every 60 s, and never dead-lettered (events.md;
 * DeadLetters). Class 4: the message is the request id and a status or exception class, never a body,
 * and there is NO cause (a client's exception can quote the response).
 */
public class LookupUnavailable extends RuntimeException {
    public LookupUnavailable(String requestId, String why) {
        super("lookup of " + requestId + " unavailable: " + why, null, false, false);
    }
}
