package com.demoutility.payments.cis;

/**
 * The CIS answered in a way the contract does not allow the processor to turn into row outcomes: a 4xx
 * (422, 401, 403 ...), retries exhausted on a 5xx or timeout, or a 200 without exactly one result per
 * payment sent. The run stays RUNNING and the job exits 1; re-running the same file finishes it (class 3).
 * The message holds the status and problem type or pointer only, never a request or response body.
 */
public class CisRefused extends RuntimeException {
    public CisRefused(String message) {
        super(message);
    }

    public CisRefused(String message, Throwable cause) {
        super(message, cause);
    }
}
