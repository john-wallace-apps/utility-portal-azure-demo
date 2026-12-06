package com.demoutility.payments.run;

import com.demoutility.contracts.events.Enums.PaymentMethod;
import com.demoutility.contracts.events.PaymentPosted;
import com.demoutility.payments.cis.CisPayments;
import com.demoutility.payments.cis.CisPayments.Result;
import com.demoutility.payments.cis.CisPaymentsClient;
import com.demoutility.payments.cis.CisRefused;
import com.demoutility.payments.file.FileRow;
import com.demoutility.payments.file.PaymentFileParser;
import com.demoutility.payments.file.PaymentFileParser.Parsed;
import com.demoutility.payments.file.PaymentReason;
import com.demoutility.payments.outbox.PaymentEvents;
import com.demoutility.payments.source.PaymentFile;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processes one bank file (docs/contracts/payment-file.md; never-exempt class 3: a payment posts once,
 * and every row of a finished run has exactly one outcome).
 *
 * <ul>
 *   <li>The run id is v5(name + SHA-256 of the bytes) ({@link RunIds}). A finished run of the same name is
 *       a duplicate run (nothing read or sent); a RUNNING one with the same id is resumed; a RUNNING one
 *       with another id (a changed file) is refused.</li>
 *   <li>Every pass re-reads the whole file with the business date fixed at the run's started_at, so stage 1
 *       decides the same way each time. Rows already quarantined in this run are final and never resent.</li>
 *   <li>Valid rows go to the CIS in chunks; each chunk's quarantined rows and POSTED events commit in one
 *       local transaction, all inserts ON CONFLICT DO NOTHING. A DUPLICATE whose original run is this run
 *       is a lost-response resend and counts as POSTED.</li>
 *   <li>Counts are written once, at finish, from a full tally ({@code WHERE status = 'RUNNING'}); the
 *       database's payment_run_counts CHECK holds posted + quarantined = total.</li>
 *   <li>A CIS refusal or failure leaves the run RUNNING: re-running the same bytes finishes it.</li>
 * </ul>
 * Logs carry the run id, file name, row numbers and counts only: never a raw row, an account or an amount.
 */
public class PaymentRunService {

    private static final Logger log = LoggerFactory.getLogger(PaymentRunService.class);
    /** payment-file.md and the payment.posted.v1 schema's fileName. */
    public static final Pattern FILE_NAME = Pattern.compile("^PAY-[0-9]{8}\\.csv$");
    static final ZoneId BUSINESS_ZONE = ZoneId.of("America/New_York");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final CisPaymentsClient cis;
    private final Clock clock;
    private final int chunkSize;

    public PaymentRunService(JdbcTemplate jdbc, TransactionTemplate tx, CisPaymentsClient cis, Clock clock, int chunkSize) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.cis = cis;
        this.clock = clock;
        this.chunkSize = chunkSize;
    }

    record Run(UUID runId, String status, Instant startedAt) {}

    public RunResult process(PaymentFile file) {
        if (!FILE_NAME.matcher(file.name()).matches()) {
            // Refused before a run row exists and before the name reaches a log (it could hold anything).
            log.warn("payment file refused: its name is not PAY-YYYYMMDD.csv (length {})", file.name().length());
            return new RunResult(RunResult.Kind.BAD_FILE_NAME, null, null, 0, 0, 0);
        }
        UUID runId = RunIds.of(file.name(), file.bytes());
        Run run = findOrStart(file, runId);
        if (!run.status().equals("RUNNING")) {
            log.info("run {}: {} is a duplicate run: already {} as run {}; nothing read or sent",
                    runId, file.name(), run.status(), run.runId());
            return new RunResult(RunResult.Kind.DUPLICATE_RUN, run.runId(), run.status(), 0, 0, 0);
        }
        if (!run.runId().equals(runId)) {
            log.warn("run {}: {} differs from the bytes RUNNING run {} started on; refused, nothing sent",
                    runId, file.name(), run.runId());
            return new RunResult(RunResult.Kind.CHANGED_FILE, run.runId(), run.status(), 0, 0, 0);
        }
        Parsed parsed = PaymentFileParser.parse(new ByteArrayInputStream(file.bytes()),
                PaymentFileParser.businessDate(run.startedAt()));
        if (!parsed.headerOk()) {
            tx.executeWithoutResult(s -> jdbc.update("""
                    UPDATE payment_run SET status = 'REJECTED', status_reason = 'BAD_HEADER', finished_at = ?
                    WHERE run_id = ? AND status = 'RUNNING'""", Timestamp.from(clock.instant()), runId));
            log.info("run {}: {} REJECTED (BAD_HEADER); nothing posted", runId, file.name());
            return new RunResult(RunResult.Kind.FINISHED, runId, "REJECTED", 0, 0, 0);
        }
        try {
            return post(file.name(), run, parsed.rows());
        } catch (CisRefused e) {
            log.warn("run {}: {} left RUNNING: {}; re-run the same file to finish it", runId, file.name(), e.getMessage());
            return new RunResult(RunResult.Kind.UNFINISHED, runId, "RUNNING", parsed.rows().size(), 0, 0);
        }
    }

    private Run findOrStart(PaymentFile file, UUID runId) {
        Run existing = find(file.name());
        if (existing != null) {
            return existing;
        }
        jdbc.update("""
                INSERT INTO payment_run (run_id, file_name, received_at, started_at, status)
                VALUES (?, ?, ?, ?, 'RUNNING') ON CONFLICT DO NOTHING""",
                runId, file.name(), Timestamp.from(file.receivedAt()), Timestamp.from(clock.instant()));
        return find(file.name()); // ours, or a concurrent starter's: the same rules apply either way
    }

    private Run find(String fileName) {
        List<Run> runs = jdbc.query("SELECT run_id, status, started_at FROM payment_run WHERE file_name = ?",
                (rs, i) -> new Run(rs.getObject(1, UUID.class), rs.getString(2), rs.getTimestamp(3).toInstant()),
                fileName);
        return runs.isEmpty() ? null : runs.get(0);
    }

    private RunResult post(String fileName, Run run, List<FileRow> rows) {
        UUID runId = run.runId();
        Set<Integer> finalRows = new HashSet<>(jdbc.queryForList(
                "SELECT row_number FROM quarantined_row WHERE run_id = ?", Integer.class, runId));
        List<FileRow> stageOne = new ArrayList<>();
        List<FileRow> toSend = new ArrayList<>();
        for (FileRow r : rows) {
            if (finalRows.contains(r.number())) {
                continue; // already has its outcome in this run: never re-checked or resent
            }
            (r.valid() ? toSend : stageOne).add(r);
        }
        tx.executeWithoutResult(s -> stageOne.forEach(r -> quarantine(runId, r, r.reason(), r.detail())));

        int posted = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (int from = 0; from < toSend.size(); from += chunkSize) {
            List<FileRow> chunk = toSend.subList(from, Math.min(from + chunkSize, toSend.size()));
            Map<String, Result> results = cis.post(new CisPayments.Batch(runId.toString(), fileName,
                    chunk.stream().map(r -> new CisPayments.Payment(r.paymentId(), r.accountIdRaw(),
                            r.amount().toPlainString(), "USD", r.paidOn(), r.method())).toList()));
            List<FileRow> postedNow = new ArrayList<>();
            tx.executeWithoutResult(s -> {
                for (FileRow r : chunk) {
                    Result res = results.get(r.paymentId());
                    switch (res.outcome()) {
                        case "POSTED" -> {
                            postedNow.add(r);
                            PaymentEvents.insert(jdbc, runId, posted(fileName, runId, r, res.postedAt()));
                        }
                        case "DUPLICATE" -> {
                            if (sameRun(res, runId)) {
                                // A resend of a row this run already posted (lost response): POSTED once.
                                postedNow.add(r);
                                PaymentEvents.insert(jdbc, runId, posted(fileName, runId, r,
                                        resentPostedAt(res, run.startedAt())));
                            } else {
                                quarantine(runId, r, PaymentReason.DUPLICATE_PAYMENT_ID, alreadyPosted(res));
                            }
                        }
                        case "ACCOUNT_NOT_FOUND" -> quarantine(runId, r, PaymentReason.ACCOUNT_NOT_FOUND, null);
                        default -> throw new CisRefused("CIS returned an unknown outcome");
                    }
                }
            });
            posted += postedNow.size();
            for (FileRow r : postedNow) {
                amount = amount.add(r.amount());
            }
        }
        // Rows posted before a crash come back DUPLICATE with this run's id on the resend, so this pass's
        // tally covers every POSTED row of the file; quarantined rows are counted from the table.
        final int postedRows = posted;
        final BigDecimal postedAmount = amount;
        Integer quarantined = jdbc.queryForObject("SELECT count(*) FROM quarantined_row WHERE run_id = ?",
                Integer.class, runId);
        String status = quarantined == 0 ? "POSTED" : "NEEDS_REVIEW";
        int updated = tx.execute(s -> jdbc.update("""
                UPDATE payment_run SET status = ?, finished_at = ?, rows_total = ?, rows_posted = ?,
                       rows_quarantined = ?, amount_posted = ?
                WHERE run_id = ? AND status = 'RUNNING'""",
                status, Timestamp.from(clock.instant()), rows.size(), postedRows, quarantined, postedAmount, runId));
        log.info("run {}: {} {} rows={} posted={} quarantined={}{}", runId, fileName, status, rows.size(),
                postedRows, quarantined, updated == 0 ? " (already finished by another instance)" : "");
        return new RunResult(RunResult.Kind.FINISHED, runId, status, rows.size(), postedRows, quarantined);
    }

    /** original.runId comes back in Postgres's lowercase form: compare as UUIDs, never as strings. */
    static boolean sameRun(Result res, UUID runId) {
        if (res.original() == null || res.original().runId() == null) {
            return false;
        }
        try {
            return UUID.fromString(res.original().runId()).equals(runId);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The NIS-5 fallback (John: no postedAt on DUPLICATE): the original posting date at the run's start time. */
    static Instant resentPostedAt(Result res, Instant runStartedAt) {
        LocalTime at = runStartedAt.atZone(BUSINESS_ZONE).toLocalTime();
        return res.original().postedOn().atTime(at).atZone(BUSINESS_ZONE).toInstant();
    }

    static String alreadyPosted(Result res) {
        if (res.original() == null) {
            return null;
        }
        String in = res.original().runId() == null ? "" : " in " + res.original().runId();
        return "Already posted " + res.original().postedOn() + in;
    }

    private static PaymentPosted posted(String fileName, UUID runId, FileRow r, Instant postedAt) {
        return new PaymentPosted(r.paymentId(), r.accountIdRaw(), r.amount(), "USD", r.paidOn(),
                PaymentMethod.valueOf(r.method()), fileName, runId.toString(), postedAt);
    }

    private void quarantine(UUID runId, FileRow r, PaymentReason reason, String detail) {
        jdbc.update("""
                INSERT INTO quarantined_row (run_id, row_number, raw, account_id, amount_raw, reason_code, reason_text, detail)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""",
                runId, r.number(), text(r.raw()), text(r.accountIdRaw()), text(r.amountRaw()), reason.name(),
                reason.text(), detail);
    }

    /** Postgres text refuses U+0000: a NUL in a bank row would fail every re-run (review F6). */
    static String text(String s) {
        return s == null ? null : s.replace('\u0000', '\uFFFD');
    }
}
