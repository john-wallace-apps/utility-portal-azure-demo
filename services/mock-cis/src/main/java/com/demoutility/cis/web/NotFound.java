package com.demoutility.cis.web;

/** 404 with fixed text: an unknown and a malformed id read the same (account-api.md, "Fail closed"). */
public class NotFound extends RuntimeException {
    public NotFound() {
        super(null, null, false, false);
    }
}
