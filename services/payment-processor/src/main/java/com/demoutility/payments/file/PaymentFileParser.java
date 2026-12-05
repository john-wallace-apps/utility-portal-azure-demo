package com.demoutility.payments.file;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Stage 1 of docs/contracts/payment-file.md: the header check, then each row's checks in the contract's
 * order (the first that applies wins), then the in-file repeat rule. Decides everything the processor
 * can decide before anything is sent to the CIS; the CIS's answer (stage 2) is the caller's.
 */
public final class PaymentFileParser {

    public static final String HEADER = "payment_id,account_id,amount,paid_on,method";
    static final ZoneId BUSINESS_ZONE = ZoneId.of("America/New_York");
    static final LocalDate EARLIEST_PAID_ON = LocalDate.of(1900, 1, 1);
    private static final Pattern PAYMENT_ID = Pattern.compile("^[A-Z0-9-]{6,40}$");
    private static final Pattern ACCOUNT_ID = Pattern.compile("^\\d{4}-\\d{4}-\\d{2}$");
    private static final Pattern AMOUNT = Pattern.compile("^\\d{1,10}(\\.\\d{1,2})?$");
    private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Set<String> METHODS = Set.of("BANK_BILL_PAY", "ACH", "LOCKBOX");

    /** The parsed file: {@code headerOk} false means REJECTED / BAD_HEADER and {@code rows} is empty. */
    public record Parsed(boolean headerOk, List<FileRow> rows) {}

    /** The business date "now" means for a run: its started_at in America/New_York, fixed for every pass. */
    public static LocalDate businessDate(java.time.Instant startedAt) {
        return startedAt.atZone(BUSINESS_ZONE).toLocalDate();
    }

    /**
     * Deterministic for a given file and {@code today}: a resumed run passes its own started_at's date,
     * so every pass makes the same stage-1 decisions (a row quarantined before a crash stays so).
     */
    public static Parsed parse(InputStream in, LocalDate today) {
        List<String> lines = readLines(in);
        if (lines.isEmpty() || !HEADER.equals(stripBom(lines.get(0)))) {
            return new Parsed(false, List.of());
        }
        List<FileRow> rows = new ArrayList<>(lines.size() - 1);
        Map<String, Integer> firstSent = new HashMap<>();
        for (int i = 1; i < lines.size(); i++) {
            FileRow row = check(i, lines.get(i), today);
            if (row.valid()) {
                Integer first = firstSent.putIfAbsent(row.paymentId(), i);
                if (first != null) {
                    // Only a repeat of a row that is SENT is a duplicate; a quarantined first copy never
                    // reached firstSent, so a later valid copy is sent (NIS-4 review round 2, class 3).
                    row = row.quarantine(PaymentReason.DUPLICATE_PAYMENT_ID, "Repeats row " + first);
                }
            }
            rows.add(row);
        }
        return new Parsed(true, rows);
    }

    static FileRow check(int number, String line, LocalDate today) {
        String[] f = line.split(",", -1);
        if (f.length != 5) {
            return bad(number, line, null, null, null, PaymentReason.BAD_ROW);
        }
        String paymentId = f[0];
        String accountId = f[1];
        String amountRaw = f[2];
        if (!PAYMENT_ID.matcher(paymentId).matches()) {
            return bad(number, line, paymentId, accountId, amountRaw, PaymentReason.BAD_ROW);
        }
        if (!AMOUNT.matcher(amountRaw).matches() || new BigDecimal(amountRaw).signum() <= 0) {
            return bad(number, line, paymentId, accountId, amountRaw, PaymentReason.BAD_AMOUNT);
        }
        LocalDate paidOn = date(f[3]);
        if (paidOn == null || paidOn.isBefore(EARLIEST_PAID_ON) || paidOn.isAfter(today)) {
            return bad(number, line, paymentId, accountId, amountRaw, PaymentReason.BAD_DATE);
        }
        if (!METHODS.contains(f[4])) {
            return bad(number, line, paymentId, accountId, amountRaw, PaymentReason.BAD_METHOD);
        }
        if (!ACCOUNT_ID.matcher(accountId).matches()) {
            // Decided here, never sent: the batch API 422s a malformed account id for the whole batch.
            return bad(number, line, paymentId, accountId, amountRaw, PaymentReason.ACCOUNT_NOT_FOUND);
        }
        BigDecimal amount = new BigDecimal(amountRaw).setScale(2, RoundingMode.UNNECESSARY);
        return new FileRow(number, line, paymentId, accountId, amountRaw, amount, paidOn, f[4], null, null);
    }

    private static FileRow bad(int number, String line, String paymentId, String accountId, String amountRaw,
            PaymentReason reason) {
        return new FileRow(number, line, paymentId, accountId, amountRaw, null, null, null, reason, null);
    }

    private static LocalDate date(String s) {
        if (!DATE.matcher(s).matches()) {
            return null;
        }
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            return null; // 2026-02-30: the pattern holds, the date is not real
        }
    }

    private static String stripBom(String s) {
        return s.startsWith("﻿") ? s.substring(1) : s;
    }

    /**
     * Lines split on \n, a trailing \r dropped from each. One newline at the end of the file is allowed;
     * any other empty line is a row (and a BAD_ROW, having one column).
     */
    static List<String> readLines(InputStream in) {
        String text;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            for (int n; (n = r.read(buf)) > 0; ) {
                sb.append(buf, 0, n);
            }
            text = sb.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (text.isEmpty()) {
            return List.of();
        }
        if (text.endsWith("\n")) {
            text = text.substring(0, text.length() - 1);
        }
        List<String> lines = new ArrayList<>();
        for (String l : text.split("\n", -1)) {
            lines.add(l.endsWith("\r") ? l.substring(0, l.length() - 1) : l);
        }
        return lines;
    }
}
