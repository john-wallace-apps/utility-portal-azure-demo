package com.demoutility.payments.file;

/**
 * The six row reason codes, exactly as docs/contracts/payment-file.md's table holds them
 * (PaymentReasonContractTest compares the two). Their texts live in that table and in the portal's
 * display map, never here (NIS-37).
 */
public enum PaymentReason {
    DUPLICATE_PAYMENT_ID,
    ACCOUNT_NOT_FOUND,
    BAD_AMOUNT,
    BAD_DATE,
    BAD_METHOD,
    BAD_ROW
}
