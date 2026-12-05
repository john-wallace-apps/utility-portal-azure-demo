package com.demoutility.contracts.events;

import com.demoutility.contracts.events.Enums.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * {@code payment.posted.v1} data: one per POSTED row, never for a DUPLICATE or quarantined row.
 * {@code amount} is serialised as a decimal string. Event id: {@link EventIds#paymentPosted}.
 */
public record PaymentPosted(
    String paymentId,
    String accountId,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
    String currency,
    LocalDate paidOn,
    PaymentMethod method,
    String fileName,
    String runId,
    Instant postedAt) implements AccountScoped {}
