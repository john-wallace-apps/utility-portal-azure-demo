package com.demoutility.cis.web;

import java.util.List;

/** A whole request refused with 422 (for a batch: nothing posted). */
public class Rejected extends RuntimeException {
    private final transient List<FieldError> errors;

    public Rejected(List<FieldError> errors) {
        super(null, null, false, false);
        this.errors = List.copyOf(errors);
    }

    public List<FieldError> errors() {
        return errors;
    }
}
