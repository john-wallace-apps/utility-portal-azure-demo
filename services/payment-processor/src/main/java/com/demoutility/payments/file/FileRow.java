package com.demoutility.payments.file;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One data row after stage 1 (payment-file.md). Either {@code valid} (every typed field set, the amount
 * at scale 2) or quarantined with a {@code reason}. {@code number} is the file's line number minus 1.
 * {@code raw} is the line as received: it goes to quarantined_row.raw, never to a log.
 */
public record FileRow(
        int number,
        String raw,
        String paymentId,
        String accountIdRaw,
        String amountRaw,
        BigDecimal amount,
        LocalDate paidOn,
        String method,
        PaymentReason reason,
        String detail) {

    public boolean valid() {
        return reason == null;
    }

    FileRow quarantine(PaymentReason why, String why2) {
        return new FileRow(number, raw, paymentId, accountIdRaw, amountRaw, amount, paidOn, method, why, why2);
    }
}
