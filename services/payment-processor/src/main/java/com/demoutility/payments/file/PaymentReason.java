package com.demoutility.payments.file;

/**
 * The six row reason codes and their ops texts, exactly as docs/contracts/payment-file.md's table holds
 * them (PaymentReasonContractTest compares the two). The text fills payment_ops.quarantined_row.reason_text.
 */
public enum PaymentReason {
    DUPLICATE_PAYMENT_ID("Duplicate payment ID (already posted)"),
    ACCOUNT_NOT_FOUND("Account not found in billing system"),
    BAD_AMOUNT("Amount is missing or isn't a valid positive amount"),
    BAD_DATE("Payment date is missing, malformed or in the future"),
    BAD_METHOD("Unknown payment method"),
    BAD_ROW("Row is malformed (wrong number of columns or a bad payment ID)");

    private final String text;

    PaymentReason(String text) {
        this.text = text;
    }

    public String text() {
        return text;
    }
}
