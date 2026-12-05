package com.demoutility.cis.payments;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** POST /internal/payments:batch, per cis-internal.openapi.yaml. */
public final class PaymentBatch {

    private PaymentBatch() {}

    public enum Method { BANK_BILL_PAY, ACH, LOCKBOX }

    public enum Outcome { POSTED, DUPLICATE, ACCOUNT_NOT_FOUND }

    /** runId is a uuid (payment_ops' run id; NIS-16 AC #8): anything else is 422. */
    public record Request(
            @NotNull @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                    message = "must be a uuid") String runId,
            // The ledger's file_name: printable text only (a NUL is refused by Postgres mid-batch otherwise).
            @NotNull @Pattern(regexp = "^[^\\p{Cntrl}]{1,255}$", message = "must be 1-255 printable characters") String fileName,
            @NotNull @Size(min = 1, max = 500, message = "must hold 1 to 500 rows") List<@NotNull @Valid Row> payments) {}

    public record Row(
            @NotNull @Pattern(regexp = "^[A-Z0-9-]{6,40}$", message = "must be 6-40 of A-Z, 0-9 and -") String paymentId,
            @NotNull @Pattern(regexp = "^\\d{4}-\\d{4}-\\d{2}$", message = "must be an account id") String accountId,
            // At most 10 digits before the point: the ledger's numeric(12,2) holds nothing larger.
            @NotNull @Pattern(regexp = "^-?\\d{1,10}\\.\\d{2}$", message = "must be a decimal with two places and at most 10 digits before the point") String amount,
            @NotNull @Pattern(regexp = "^USD$", message = "must be USD") String currency,
            @NotNull LocalDate paidOn,
            @NotNull Method method) {}

    public record Original(String runId, LocalDate postedOn) {}

    public record Result(String paymentId, Outcome outcome, Instant postedAt, Original original) {
        static Result posted(String id, Instant at) {
            return new Result(id, Outcome.POSTED, at, null);
        }

        static Result duplicate(String id, Original original) {
            return new Result(id, Outcome.DUPLICATE, null, original);
        }

        static Result accountNotFound(String id) {
            return new Result(id, Outcome.ACCOUNT_NOT_FOUND, null, null);
        }
    }

    public record Response(String runId, List<Result> results) {}
}
