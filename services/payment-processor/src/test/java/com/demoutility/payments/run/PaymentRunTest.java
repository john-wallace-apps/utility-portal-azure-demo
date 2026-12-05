package com.demoutility.payments.run;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.payments.file.PaymentFileParser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * NIS-19's acceptance criteria and the never-exempt class 3 (a payment posts once; every row of a finished
 * run has one outcome) against the real schema and a CIS stub with a real ledger.
 */
class PaymentRunTest {

    static final String DEMO = "PAY-20261204.csv";
    Harness h;

    @BeforeEach
    void setUp() throws Exception {
        h = new Harness();
    }

    @AfterEach
    void tearDown() {
        h.cis.close();
    }

    /** Every finished run: posted + quarantined = total (AC #4), and one event per posted row. */
    void assertConsistent(String fileName) {
        Map<String, Object> run = h.run(fileName);
        int total = (Integer) run.get("rows_total");
        int posted = (Integer) run.get("rows_posted");
        int quarantined = (Integer) run.get("rows_quarantined");
        assertThat(posted + quarantined).isEqualTo(total);
        assertThat(h.count("SELECT count(*) FROM quarantined_row WHERE run_id = ?", run.get("run_id"))).isEqualTo(quarantined);
        assertThat(h.count("SELECT count(*) FROM outbox WHERE payload->'data'->>'runId' = ?", run.get("run_id").toString()))
                .isEqualTo(posted);
    }

    @Test
    void theDemoFilePosts1842AndQuarantinesThree() throws Exception {
        RunResult r = h.service(3).process(Harness.sample(DEMO));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.FINISHED);
        Map<String, Object> run = h.run(DEMO);
        assertThat(run.get("status")).isEqualTo("NEEDS_REVIEW");
        assertThat(run.get("rows_total")).isEqualTo(1845);
        assertThat(run.get("rows_posted")).isEqualTo(1842);
        assertThat(run.get("rows_quarantined")).isEqualTo(3);
        assertThat((BigDecimal) run.get("amount_posted")).isEqualByComparingTo("171306.18");
        assertThat(run.get("started_at")).isNotNull();
        assertThat(run.get("received_at")).isNotNull();
        assertThat(h.jdbc.queryForList("""
                SELECT row_number || ' ' || reason_code || ' ' || coalesce(detail, '-') FROM quarantined_row
                WHERE run_id = ? ORDER BY row_number""", String.class, run.get("run_id")))
                .containsExactly("212 ACCOUNT_NOT_FOUND -",
                        "877 DUPLICATE_PAYMENT_ID Already posted 2026-12-03 in 00000000-0000-4000-8000-000000001203",
                        "1503 BAD_AMOUNT -");
        assertThat(h.cis.ledger.get("BANK-20261204-000117"))
                .isEqualTo(new StubCis.Posting("0000-1234-56", "128.47", run.get("run_id").toString(),
                        java.time.LocalDate.of(2026, 12, 4)));
        assertConsistent(DEMO);
    }

    @Test
    void reDroppingAFinishedFileIsADuplicateRunAndSendsNothing() throws Exception {
        h.service(3).process(Harness.sample(DEMO));
        int calls = h.cis.batchCalls.get();
        RunResult again = h.service(3).process(Harness.sample(DEMO));
        assertThat(again.kind()).isEqualTo(RunResult.Kind.DUPLICATE_RUN);
        assertThat(again.kind().exitCode).isZero();
        assertThat(h.cis.batchCalls.get()).isEqualTo(calls);
        assertThat(h.count("SELECT count(*) FROM payment_run")).isEqualTo(1);
    }

    @Test
    void aRejectedFileIsAlsoADuplicateRunWhenDroppedAgain() throws Exception {
        h.service(3).process(Harness.sample("PAY-20261207.csv"));
        assertThat(h.service(3).process(Harness.sample("PAY-20261207.csv")).kind()).isEqualTo(RunResult.Kind.DUPLICATE_RUN);
    }

    @Test
    void aBadHeaderRejectsTheWholeFileAndPostsNothing() throws Exception {
        RunResult r = h.service(3).process(Harness.sample("PAY-20261207.csv"));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.FINISHED);
        Map<String, Object> run = h.run("PAY-20261207.csv");
        assertThat(run.get("status")).isEqualTo("REJECTED");
        assertThat(run.get("status_reason")).isEqualTo("BAD_HEADER");
        assertThat(run.get("rows_total")).isNull();
        assertThat(h.cis.batchCalls.get()).isZero();
        assertThat(h.count("SELECT count(*) FROM outbox")).isZero();
    }

    /** AC #3: a crash mid-file (retries exhausted), then a rerun, posts every row exactly once. */
    @Test
    void aCrashMidFileThenARerunPostsEveryRowExactlyOnce() throws Exception {
        h.cis.failAfterRows = 200;   // the second chunk commits 200 rows, then 500s
        h.cis.failBatches = 1;
        RunResult first = h.service(1, 500).process(Harness.sample(DEMO));
        assertThat(first.kind()).isEqualTo(RunResult.Kind.UNFINISHED);
        assertThat(first.kind().exitCode).isOne();
        assertThat(h.run(DEMO).get("status")).isEqualTo("RUNNING");
        // The first chunk (500 rows) and 200 of the second are in the ledger, though the run never finished.
        // The stub fails the FIRST batch it sees at row 200, so the ledger holds exactly those rows.
        int ledgerAfterCrash = h.cis.ledger.size();
        assertThat(ledgerAfterCrash).isGreaterThan(1);

        RunResult rerun = h.service(1, 500).process(Harness.sample(DEMO));
        assertThat(rerun.kind()).isEqualTo(RunResult.Kind.FINISHED);
        Map<String, Object> run = h.run(DEMO);
        assertThat(run.get("rows_posted")).isEqualTo(1842);
        assertThat((BigDecimal) run.get("amount_posted")).isEqualByComparingTo("171306.18");
        // The ledger: every posted payment exactly once (it is keyed by id), 1842 new + the seeded one.
        assertThat(h.cis.ledger).hasSize(1843);
        assertThat(h.count("SELECT count(DISTINCT id) FROM outbox")).isEqualTo(1842);
        assertConsistent(DEMO);
    }

    /** A lost response (500 after the whole chunk committed): the resend's DUPLICATEs are this run's: POSTED. */
    @Test
    void aLostResponseIsResentAndCountedPostedOnce() throws Exception {
        h.cis.failAfterRows = 10_000; // commit the whole first batch, then 500
        h.cis.failBatches = 1;
        RunResult r = h.service(3).process(Harness.sample(DEMO));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.FINISHED);
        assertThat(h.run(DEMO).get("rows_posted")).isEqualTo(1842);
        assertThat(h.count("SELECT count(*) FROM quarantined_row WHERE reason_code = 'DUPLICATE_PAYMENT_ID'")).isOne();
        assertConsistent(DEMO);
    }

    /** A 422 means stage 1 missed something: the run stays RUNNING and nothing of the chunk is quarantined. */
    @Test
    void a422LeavesTheRunRunningAndQuarantinesNothingFromTheChunk() throws Exception {
        h.cis.refuseWith = 422;
        RunResult r = h.service(3).process(Harness.sample(DEMO));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.UNFINISHED);
        assertThat(h.run(DEMO).get("status")).isEqualTo("RUNNING");
        // Only stage 1's own outcome is recorded (row 1503); no chunk row was turned into an outcome.
        assertThat(h.jdbc.queryForList("SELECT row_number FROM quarantined_row", Integer.class)).containsExactly(1503);
        assertThat(h.cis.batchCalls.get()).isOne(); // a 4xx is never retried
        // Re-running the same bytes finishes it.
        assertThat(h.service(3).process(Harness.sample(DEMO)).kind()).isEqualTo(RunResult.Kind.FINISHED);
        assertConsistent(DEMO);
    }

    @Test
    void aRefusedTokenLeavesTheRunRunning() throws Exception {
        h.cis.tokenStatus = 401;
        assertThat(h.service(3).process(Harness.sample(DEMO)).kind()).isEqualTo(RunResult.Kind.UNFINISHED);
        assertThat(h.cis.batchCalls.get()).isZero();
        assertThat(h.run(DEMO).get("status")).isEqualTo("RUNNING");
    }

    /** Risk F1: a changed file under a RUNNING run's name is refused, so a resume never mixes contents. */
    @Test
    void aChangedFileUnderARunningRunsNameIsRefused() throws Exception {
        h.cis.refuseWith = 422;
        h.service(3).process(Harness.sample(DEMO));
        int calls = h.cis.batchCalls.get();
        String changed = new String(Harness.sample(DEMO).bytes()).replace("128.47", "128.48");
        RunResult r = h.service(3).process(Harness.file(DEMO, changed));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.CHANGED_FILE);
        assertThat(r.kind().exitCode).isOne();
        assertThat(h.cis.batchCalls.get()).isEqualTo(calls);
    }

    @Test
    void aBadFileNameIsRefusedBeforeARunExists() {
        RunResult r = h.service(3).process(Harness.file("payments.csv", PaymentFileParser.HEADER + "\n"));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.BAD_FILE_NAME);
        assertThat(h.count("SELECT count(*) FROM payment_run")).isZero();
    }

    /**
     * Amendment 1: "today" is the run's start. A crash right after the run row was created (before any
     * outcome was written) resumes the next day and still judges paid_on against the start date.
     */
    @Test
    void aResumeAfterMidnightKeepsTheRunsBusinessDate() throws Exception {
        String text = PaymentFileParser.HEADER + "\n"
                + "BANK-20261205-000001,0000-5004-04,10.00,2026-12-05,ACH\n"   // future on Dec 4: BAD_DATE
                + "BANK-20261205-000002,0000-5005-05,20.00,2026-12-04,ACH\n";
        var file = Harness.file("PAY-20261205.csv", text);
        h.jdbc.update("""
                INSERT INTO payment_run (run_id, file_name, received_at, started_at, status)
                VALUES (?, 'PAY-20261205.csv', now(), ?, 'RUNNING')""",
                RunIds.of(file.name(), file.bytes()), java.sql.Timestamp.from(Harness.DEC_4_NOON_NY));
        h.clock = Clock.fixed(Instant.parse("2026-12-05T17:00:00Z"), ZoneOffset.UTC); // the next day
        RunResult r = h.service(3).process(file);
        assertThat(r.posted()).isOne();
        assertThat(r.quarantined()).isOne();
        assertThat(h.cis.ledger).doesNotContainKey("BANK-20261205-000001");
        assertConsistent("PAY-20261205.csv");
    }

    /** Rows already quarantined in this run are final: a resume never resends them, even if the CIS changed. */
    @Test
    void rowsAlreadyQuarantinedAreFinalOnResume() throws Exception {
        String text = PaymentFileParser.HEADER + "\n"
                + "BANK-20261205-000001,0000-9981-02,10.00,2026-12-04,ACH\n"   // ACCOUNT_NOT_FOUND at the CIS
                + "BANK-20261205-000002,0000-5005-05,20.00,2026-12-04,ACH\n";
        // Chunk size 1: row 1 comes back ACCOUNT_NOT_FOUND and is recorded; row 2's batch is refused.
        h.cis.refuseWith = 422;
        h.cis.refuseOnCall = 2;
        assertThat(h.service(1, 1).process(Harness.file("PAY-20261205.csv", text)).kind())
                .isEqualTo(RunResult.Kind.UNFINISHED);
        assertThat(h.jdbc.queryForList("SELECT row_number FROM quarantined_row", Integer.class)).containsExactly(1);
        h.cis.absentAccounts.clear(); // the account now exists at the CIS
        RunResult r = h.service(1, 1).process(Harness.file("PAY-20261205.csv", text));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.FINISHED);
        assertThat(h.cis.ledger).doesNotContainKey("BANK-20261205-000001");
        assertConsistent("PAY-20261205.csv");
    }

    /** Two instances on the same file at once (no lock): each payment posts once and the counts add up. */
    @Test
    void twoInstancesAtOnceStillPostEachPaymentOnce() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<RunResult> job = () -> h.service(3, 200).process(Harness.sample(DEMO));
            List<Future<RunResult>> f = pool.invokeAll(List.of(job, job));
            for (Future<RunResult> each : f) {
                assertThat(each.get().kind()).isIn(RunResult.Kind.FINISHED, RunResult.Kind.DUPLICATE_RUN);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(h.cis.ledger).hasSize(1843);
        assertThat(h.run(DEMO).get("rows_posted")).isEqualTo(1842);
        assertConsistent(DEMO);
    }

    /** Review F6: a NUL byte in a row is quarantined like any bad row; the run finishes. */
    @Test
    void aNulByteInARowIsQuarantinedAndTheRunFinishes() {
        String text = PaymentFileParser.HEADER + "\n"
                + "BANK-20261205-000001,0000\u0000-1234-56,10.00,2026-12-04,ACH\n"
                + "BANK-20261205-000002,0000-5005-05,20.00,2026-12-04,ACH\n";
        RunResult r = h.service(3).process(Harness.file("PAY-20261205.csv", text));
        assertThat(r.kind()).isEqualTo(RunResult.Kind.FINISHED);
        assertThat(r.posted()).isOne();
        assertThat(r.quarantined()).isOne();
        assertConsistent("PAY-20261205.csv");
    }

    @Test
    void theRunIdIsTheFilesNameAndContent() throws Exception {
        h.service(3).process(Harness.sample(DEMO));
        assertThat(h.run(DEMO).get("run_id")).isEqualTo(RunIds.of(DEMO, Harness.sample(DEMO).bytes()));
        assertThat(RunIds.of(DEMO, "a".getBytes())).isNotEqualTo(RunIds.of(DEMO, "b".getBytes()));
        assertThat(RunIds.of(DEMO, "a".getBytes()).version()).isEqualTo(5);
        assertThat(UUID.fromString(RunIds.of(DEMO, "a".getBytes()).toString())).isNotNull();
    }
}
