package com.demoutility.cis.requests;

/**
 * A requested event that must never become a work item: unreadable, unknown to the Account Service, or
 * for another account. Dead-lettered after 3 attempts. Class 4: the message is an event or request id and
 * a fixed reason only, and there is no cause.
 */
public class Refused extends RuntimeException {
    public Refused(String id, String reason) {
        super(id + ": " + reason, null, false, false);
    }
}
