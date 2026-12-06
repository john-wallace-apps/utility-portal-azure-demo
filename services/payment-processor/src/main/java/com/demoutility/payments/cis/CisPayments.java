package com.demoutility.payments.cis;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** The request and response of contracts/cis-internal.openapi.yaml postPaymentsBatch. */
public final class CisPayments {

    private CisPayments() {}

    public record Batch(String runId, String fileName, List<Payment> payments) {}

    public record Payment(String paymentId, String accountId, String amount, String currency, LocalDate paidOn,
            String method) {}

    public record BatchResult(String runId, List<Result> results) {}

    public record Result(String paymentId, String outcome, Instant postedAt, Original original) {}

    public record Original(String runId, LocalDate postedOn) {}
}
