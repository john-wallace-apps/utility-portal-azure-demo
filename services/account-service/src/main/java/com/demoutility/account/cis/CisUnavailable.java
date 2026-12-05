package com.demoutility.account.cis;

/** The CIS did not give a usable answer. The reason is fixed text or a status number, never a body. */
public class CisUnavailable extends RuntimeException {

    public CisUnavailable(String reason) {
        super(reason, null, false, false);
    }
}
