package com.demoutility.dbschema;

import static com.demoutility.dbschema.SchemaDatabase.SERVICES;
import static com.demoutility.dbschema.SchemaDatabase.queryOne;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The committed payment-file samples (local/sample-files, docs/contracts/payment-file.md "Sample files")
 * agree with the SEEDED database, which holds the accounts and payments they name, and with the account-api
 * ops examples, which hold the demo file counts. The generator keeps
 * copies of a few seed values; this test is what stops those copies drifting from the seed.
 */
class SampleFilesTest {

    static final Path DIR = SERVICES.resolveSibling("local/sample-files");
    static final String HEADER = "payment_id,account_id,amount,paid_on,method";
    static final List<String> LIVE = List.of("PAY-20261204.csv", "PAY-20261206.csv", "PAY-20261207.csv");

    record Row(int number, String paymentId, String accountId, String amount, String paidOn, String method) {}

    @BeforeAll
    static void prepare() throws Exception {
        SchemaDatabase.ensurePrepared();
    }

    static List<String> lines(String file) throws Exception {
        String text = Files.readString(DIR.resolve(file));
        assertThat(text).as(file + " ends with one newline, no blank line").endsWith("\n").doesNotContain("\n\n");
        assertThat(text).as(file + " uses \\n line endings").doesNotContain("\r");
        return List.of(text.split("\n"));
    }

    /** Data rows keyed by row number: the file's line number minus 1 (payment-file.md "Row number"). */
    static Map<Integer, Row> rows(String file) throws Exception {
        List<String> lines = lines(file);
        Map<Integer, Row> rows = new TreeMap<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] f = lines.get(i).split(",", -1);
            assertThat(f).as(file + " row " + i + " has five columns").hasSize(5);
            rows.put(i, new Row(i, f[0], f[1], f[2], f[3], f[4]));
        }
        return rows;
    }

    static boolean accountExists(String id) throws Exception {
        return "1".equals(queryOne("cis_svc", "SELECT count(*) FROM customer_account WHERE id = '" + id + "'"));
    }

    static String inList(Set<String> values) {
        return "'" + String.join("','", values) + "'";
    }

    // --- PAY-20261204.csv, the live demo drop: the account-api ops examples are the one home of its numbers ---

    static final Path API = SERVICES.resolveSibling("contracts/account-api.openapi.yaml");
    static final Matcher RUN;
    static final int NOT_FOUND;
    static final int DUPLICATE;
    static final int BAD_AMOUNT;

    static {
        try {
            String api = Files.readString(API);
            RUN = Pattern.compile("fileName: PAY-20261204\\.csv,.*rowsTotal: (\\d+), rowsPosted: (\\d+), "
                    + "rowsQuarantined: (\\d+), postedAmount: '([\\d.]+)'").matcher(api);
            if (!RUN.find()) {
                throw new IllegalStateException("no getPaymentRuns example for PAY-20261204.csv in " + API);
            }
            // Only getQuarantinedRows' own example: from its operationId to the next operation's.
            int from = api.indexOf("operationId: getQuarantinedRows");
            int to = api.indexOf("operationId:", from + 1);
            String quarantine = api.substring(from, to < 0 ? api.length() : to);
            Map<String, Integer> at = new TreeMap<>();
            Matcher q = Pattern.compile("rowNumber: (\\d+), .*reasonCode: (\\w+),").matcher(quarantine);
            while (q.find()) {
                if (at.put(q.group(2), Integer.parseInt(q.group(1))) != null) {
                    throw new IllegalStateException("getQuarantinedRows example has two " + q.group(2) + " rows");
                }
            }
            if (from < 0 || !at.keySet().equals(Set.of("ACCOUNT_NOT_FOUND", "DUPLICATE_PAYMENT_ID", "BAD_AMOUNT"))) {
                throw new IllegalStateException("getQuarantinedRows example should hold one row per planted code, has " + at);
            }
            NOT_FOUND = at.get("ACCOUNT_NOT_FOUND");
            DUPLICATE = at.get("DUPLICATE_PAYMENT_ID");
            BAD_AMOUNT = at.get("BAD_AMOUNT");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Test
    void theDemoFileHasTheExamplesCountsAndTotal() throws Exception {
        assertThat(lines("PAY-20261204.csv").get(0)).isEqualTo(HEADER);
        Map<Integer, Row> rows = rows("PAY-20261204.csv");
        assertThat(rows).hasSize(Integer.parseInt(RUN.group(1)));
        assertThat(Set.of(NOT_FOUND, DUPLICATE, BAD_AMOUNT)).hasSize(Integer.parseInt(RUN.group(3)));
        List<Row> good = rows.values().stream()
                .filter(r -> r.number() != NOT_FOUND && r.number() != DUPLICATE && r.number() != BAD_AMOUNT)
                .toList();
        assertThat(good).hasSize(Integer.parseInt(RUN.group(2)));
        BigDecimal posted = good.stream().map(r -> new BigDecimal(r.amount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(posted).isEqualByComparingTo(RUN.group(4));
    }

    @Test
    void theNotFoundRowNamesAnAccountTheSeedLacks() throws Exception {
        Row r = rows("PAY-20261204.csv").get(NOT_FOUND);
        assertThat(r.accountId()).isEqualTo("0000-9981-02");
        assertThat(accountExists(r.accountId())).as("absent on purpose").isFalse();
    }

    /** Class 3: the duplicate repeats a posted payment exactly, so the demo shows a second posting refused. */
    @Test
    void theDuplicateRowRepeatsASeededPaymentExactly() throws Exception {
        Row r = rows("PAY-20261204.csv").get(DUPLICATE);
        assertThat(queryOne("cis_svc", "SELECT account_id || ' ' || amount || ' ' || paid_on FROM payment WHERE payment_id = '"
                + r.paymentId() + "'"))
                .isEqualTo(r.accountId() + " " + r.amount() + " " + r.paidOn());
    }

    @Test
    void theBadAmountRowIsOnARealAccountWithALetterInTheAmount() throws Exception {
        Row r = rows("PAY-20261204.csv").get(BAD_AMOUNT);
        assertThat(r.amount()).isEqualTo("12O.50");
        assertThat(accountExists(r.accountId())).isTrue();
    }

    /** Every other row would post: well formed, a seeded account, a fresh id. */
    @Test
    void everyOtherRowIsGood() throws Exception {
        assertGood("PAY-20261204.csv", Set.of(NOT_FOUND, DUPLICATE, BAD_AMOUNT));
    }

    /** The drop pays the demo account's November bill once, so Jordan's balance goes to 0.00 live. */
    @Test
    void theDemoAccountIsPaidOnceForItsBalance() throws Exception {
        List<Row> demo = rows("PAY-20261204.csv").values().stream().filter(r -> r.accountId().equals("0000-1234-56")).toList();
        assertThat(demo).hasSize(1);
        assertThat(queryOne("cis_svc", """
                SELECT (SELECT sum(amount) FROM statement WHERE account_id = '0000-1234-56')
                     - (SELECT sum(amount) FROM payment WHERE account_id = '0000-1234-56')"""))
                .isEqualTo(demo.get(0).amount());
    }

    // --- the other samples ---

    @Test
    void theCleanFileIsAllGoodAndNeverPaysTheDemoAccount() throws Exception {
        assertThat(lines("PAY-20261206.csv").get(0)).isEqualTo(HEADER);
        assertGood("PAY-20261206.csv", Set.of());
        assertThat(rows("PAY-20261206.csv").values()).noneMatch(r -> r.accountId().equals("0000-1234-56"));
    }

    @Test
    void theBadHeaderFileDiffersOnlyInItsHeader() throws Exception {
        assertThat(lines("PAY-20261207.csv").get(0)).isNotEqualTo(HEADER).isEqualTo("payment_id,account_number,amount,paid_on,method");
        assertGood("PAY-20261207.csv", Set.of());
    }

    /** A live sample must not be a seeded run, or the processor reports it as a duplicate run unread. */
    @Test
    void noLiveSampleIsASeededRun() throws Exception {
        List<String> onDisk;
        try (var files = Files.list(DIR)) {
            onDisk = files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".csv")).sorted().toList();
        }
        assertThat(queryOne("payment_svc", "SELECT coalesce(string_agg(file_name, ','), '') FROM payment_run WHERE file_name IN ("
                + inList(new LinkedHashSet<>(onDisk)) + ")")).as("samples that are seeded runs").isEmpty();
        assertThat(onDisk).as("the samples are exactly the contract's three").containsExactlyElementsOf(LIVE);
    }

    /** Payment ids are unique across all samples; only the planted duplicate collides with the ledger. */
    @Test
    void paymentIdsAreFreshAcrossTheSamples() throws Exception {
        Set<String> ids = new LinkedHashSet<>();
        int count = 0;
        for (String f : LIVE) {
            for (Row r : rows(f).values()) {
                ids.add(r.paymentId());
                count++;
            }
        }
        assertThat(ids).as("no id repeats across the samples").hasSize(count);
        assertThat(queryOne("cis_svc", "SELECT string_agg(payment_id, ',') FROM payment WHERE payment_id IN (" + inList(ids) + ")"))
                .isEqualTo("BANK-20261203-000877");
    }

    private static void assertGood(String file, Set<Integer> except) throws Exception {
        List<String> bad = new ArrayList<>();
        Set<String> accounts = new LinkedHashSet<>();
        for (Row r : rows(file).values()) {
            if (except.contains(r.number())) {
                continue;
            }
            accounts.add(r.accountId());
            if (!r.paymentId().matches("[A-Z0-9-]{6,40}")
                    || !r.amount().matches("\\d{1,10}\\.\\d{2}") || new BigDecimal(r.amount()).signum() <= 0
                    || !r.paidOn().matches("2026-12-0[1-4]")
                    || !Set.of("BANK_BILL_PAY", "ACH", "LOCKBOX").contains(r.method())) {
                bad.add(file + " row " + r.number());
            }
        }
        assertThat(bad).as("malformed good rows").isEmpty();
        assertThat(queryOne("cis_svc", "SELECT count(*) FROM customer_account WHERE id IN (" + inList(accounts) + ")"))
                .as(file + ": every good row's account is seeded").isEqualTo(String.valueOf(accounts.size()));
    }
}
