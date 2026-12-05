package com.demoutility.payments.source;

import java.time.Instant;

/**
 * One bank file as the processor receives it. {@code name} is the base name (payment-file.md: never a
 * path); {@code receivedAt} fills payment_run.received_at. NIS-20 adds the blob source; this card reads
 * a local path ({@link LocalFileSource}).
 */
public record PaymentFile(String name, Instant receivedAt, byte[] bytes) {}
