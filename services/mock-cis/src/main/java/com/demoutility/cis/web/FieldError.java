package com.demoutility.cis.web;

/** One entry of a 422's errors[]: an RFC 6901 pointer into the body and a fixed message (never the value). */
public record FieldError(String pointer, String message) {}
