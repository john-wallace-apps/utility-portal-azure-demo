package com.demoutility.payments.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.payments.file.PaymentFileParser.Parsed;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Stage 1 of docs/contracts/payment-file.md, row by row. */
class PaymentFileParserTest {

    /** 2026-12-05 03:00 UTC is still Dec 4 in New York: the business date decides "future". */
    static final java.time.LocalDate TODAY = PaymentFileParser.businessDate(Instant.parse("2026-12-05T03:00:00Z"));
    static final String H = PaymentFileParser.HEADER + "\n";

    static Parsed parse(String text) {
        return PaymentFileParser.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), TODAY);
    }

    static FileRow one(String line) {
        Parsed p = parse(H + line + "\n");
        assertThat(p.rows()).hasSize(1);
        return p.rows().get(0);
    }

    @Test
    void aGoodRowIsValidWithItsAmountAtScaleTwo() {
        FileRow r = one("BANK-20261204-000001,0000-1234-56,96.2,2026-12-04,ACH");
        assertThat(r.valid()).isTrue();
        assertThat(r.amount().toPlainString()).isEqualTo("96.20");
        assertThat(r.number()).isEqualTo(1);
        assertThat(one("BANK-20261204-000001,0000-1234-56,96,2026-12-04,ACH").amount().toPlainString()).isEqualTo("96.00");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
        "BANK1,0000-1234-56,1.00,2026-12-01,ACH                  | BAD_ROW",     // id too short (5)
        "bank-20261204-1,0000-1234-56,1.00,2026-12-01,ACH        | BAD_ROW",     // lower case
        "BANK-20261204-1,0000-1234-56,1.00,2026-12-01            | BAD_ROW",     // four columns
        "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,ACH,x      | BAD_ROW",     // six columns
        "\"BANK-20261204-1\",0000-1234-56,1.00,2026-12-01,ACH    | BAD_ROW",     // quoted: no quoting
        "BANK-20261204-1,0000-1234-56,12O.50,2026-12-01,ACH      | BAD_AMOUNT",  // the letter O
        "BANK-20261204-1,0000-1234-56,0.00,2026-12-01,ACH        | BAD_AMOUNT",
        "BANK-20261204-1,0000-1234-56,-5.00,2026-12-01,ACH       | BAD_AMOUNT",
        "BANK-20261204-1,0000-1234-56,1.005,2026-12-01,ACH       | BAD_AMOUNT",
        "BANK-20261204-1,0000-1234-56,12345678901.00,2026-12-01,ACH | BAD_AMOUNT", // 11 integer digits
        "BANK-20261204-1,0000-1234-56, 1.00,2026-12-01,ACH       | BAD_AMOUNT",  // not trimmed
        "BANK-20261204-1,0000-1234-56,,2026-12-01,ACH            | BAD_AMOUNT",
        "BANK-20261204-1,0000-1234-56,1.00,2026-02-30,ACH        | BAD_DATE",    // not a real date
        "BANK-20261204-1,0000-1234-56,1.00,12/01/2026,ACH        | BAD_DATE",
        "BANK-20261204-1,0000-1234-56,1.00,2026-12-05,ACH        | BAD_DATE",    // NY is still Dec 4
        "BANK-20261204-1,0000-1234-56,1.00,1899-12-31,ACH        | BAD_DATE",    // CIS 422s it
        "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,WIRE       | BAD_METHOD",
        "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,ach        | BAD_METHOD",
        "BANK-20261204-1,1234-56,1.00,2026-12-01,ACH             | ACCOUNT_NOT_FOUND", // malformed: never sent
        // Precedence: the first rule in the contract's order wins.
        "BANK1,1234-56,12O.50,bad,WIRE                           | BAD_ROW",
        "BANK-20261204-1,1234-56,12O.50,bad,WIRE                 | BAD_AMOUNT",
        "BANK-20261204-1,1234-56,1.00,bad,WIRE                   | BAD_DATE",
        "BANK-20261204-1,1234-56,1.00,2026-12-01,WIRE            | BAD_METHOD",
    })
    void stageOneDecidesTheFirstRuleThatApplies(String line, PaymentReason expected) {
        FileRow r = one(line.strip());
        assertThat(r.reason()).isEqualTo(expected);
        assertThat(r.raw()).isEqualTo(line.strip());
    }

    @Test
    void theBusinessDateIsNewYorks() {
        assertThat(TODAY).isEqualTo(java.time.LocalDate.of(2026, 12, 4));
    }

    @Test
    void theBoundaryDateIsTodayInNewYorkAndEighteenHundredIsOut() {
        assertThat(one("BANK-20261204-1,0000-1234-56,1.00,2026-12-04,ACH").valid()).isTrue();
        assertThat(one("BANK-20261204-1,0000-1234-56,1.00,1900-01-01,ACH").valid()).isTrue();
        assertThat(one("BANK-20261204-1,0000-1234-56,9999999999.99,2026-12-01,ACH").valid()).isTrue();
    }

    @Test
    void aWrongHeaderRejectsTheWholeFile() {
        assertThat(parse("payment_id,account_number,amount,paid_on,method\nx\n").headerOk()).isFalse();
        assertThat(parse("").headerOk()).isFalse();
        assertThat(parse("PAYMENT_ID,account_id,amount,paid_on,method\n").headerOk()).isFalse();
        assertThat(parse(PaymentFileParser.HEADER + " \n").headerOk()).isFalse();
    }

    @Test
    void aBomAndCrlfAreAcceptedAndOneTrailingNewlineIsNotARow() {
        Parsed p = parse("﻿" + PaymentFileParser.HEADER + "\r\nBANK-20261204-1,0000-1234-56,1.00,2026-12-01,ACH\r\n");
        assertThat(p.headerOk()).isTrue();
        assertThat(p.rows()).singleElement().matches(FileRow::valid);
        assertThat(parse(H).rows()).isEmpty();
    }

    @Test
    void anEmptyLineInsideTheFileIsABadRowAndKeepsTheNumbering() {
        Parsed p = parse(H + "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,ACH\n\nBANK-20261204-3,0000-1234-56,1.00,2026-12-01,ACH\n\n");
        assertThat(p.rows()).extracting(FileRow::number).containsExactly(1, 2, 3, 4);
        assertThat(p.rows()).extracting(FileRow::reason)
                .containsExactly(null, PaymentReason.BAD_ROW, null, PaymentReason.BAD_ROW);
    }

    /** Class 3: an in-file repeat of a SENT row is a duplicate; a repeat of a quarantined row is sent. */
    @Test
    void inFileRepeatsCompareOnlyWithTheFirstRowSent() {
        Parsed p = parse(H
                + "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,ACH\n"     // 1 sent
                + "BANK-20261204-1,0000-1234-56,1.00,2026-12-01,ACH\n"     // 2 repeat of 1
                + "BANK-20261204-2,0000-1234-56,12O.50,2026-12-01,ACH\n"   // 3 BAD_AMOUNT, not sent
                + "BANK-20261204-2,0000-1234-56,12.50,2026-12-01,ACH\n"    // 4 valid: sent
                + "BANK-20261204-2,0000-1234-56,12.50,2026-12-01,ACH\n");  // 5 repeat of 4
        assertThat(p.rows()).extracting(r -> r.reason() + " " + r.detail()).containsExactly(
                "null null",
                "DUPLICATE_PAYMENT_ID Repeats row 1",
                "BAD_AMOUNT null",
                "null null",
                "DUPLICATE_PAYMENT_ID Repeats row 4");
    }

    @Test
    void theDemoSampleHasThreeStageOneOutcomesOnly() throws Exception {
        Path demo = Path.of("..").toAbsolutePath().normalize().resolveSibling("local/sample-files/PAY-20261204.csv");
        Parsed p = PaymentFileParser.parse(Files.newInputStream(demo), TODAY);
        assertThat(p.rows()).hasSize(1845);
        // Stage 1 catches only the bad amount; not-found and the ledger duplicate are the CIS's answer.
        List<String> bad = p.rows().stream().filter(r -> !r.valid())
                .map(r -> r.number() + " " + r.reason()).collect(Collectors.toList());
        assertThat(bad).containsExactly("1503 BAD_AMOUNT");
    }
}
