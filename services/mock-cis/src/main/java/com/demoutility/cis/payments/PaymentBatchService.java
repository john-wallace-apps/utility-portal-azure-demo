package com.demoutility.cis.payments;

import com.demoutility.cis.payments.PaymentBatch.Original;
import com.demoutility.cis.payments.PaymentBatch.Request;
import com.demoutility.cis.payments.PaymentBatch.Response;
import com.demoutility.cis.payments.PaymentBatch.Result;
import com.demoutility.cis.payments.PaymentBatch.Row;
import com.demoutility.cis.web.FieldError;
import com.demoutility.cis.web.Rejected;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Posts a payments batch (never-exempt class 3: no payment posted twice, no row without an outcome).
 *
 * <ol>
 *   <li>The whole request is checked first; any bad row is a 422 for the whole batch and nothing is
 *       posted (the schema rules by Bean Validation, then the two rules it cannot express here).</li>
 *   <li>Each row is ONE autocommitted INSERT, so it commits on its own and is never half-written. The
 *       ledger's constraints decide the outcome: the primary key (payment_pkey) is THE guard against
 *       double posting, so a concurrent resend cannot slip past a pre-check; the account foreign key
 *       decides ACCOUNT_NOT_FOUND. Postgres checks the key before the foreign key, so a paymentId already
 *       in the ledger is DUPLICATE even if its account is unknown (tested).</li>
 *   <li>Any other failure propagates as a 5xx: the rows before it are posted, it and the rest are not,
 *       and the caller resends the same body (earlier rows come back DUPLICATE with its own runId).</li>
 * </ol>
 */
@Service
public class PaymentBatchService {

    static final String PAYMENT_KEY = "payment_pkey";
    static final String ACCOUNT_FK = "payment_account_id_fkey";

    private final JdbcClient db;

    public PaymentBatchService(JdbcClient db) {
        this.db = db;
    }

    public Response post(Request batch) {
        checkWholeBatch(batch.payments());
        UUID runId = UUID.fromString(batch.runId());
        List<Result> results = new ArrayList<>(batch.payments().size());
        for (Row row : batch.payments()) {
            results.add(postOne(runId, batch.fileName(), row));
        }
        return new Response(batch.runId(), results);
    }

    /** paidOn outside this range is refused up front (Postgres would reject the far ones mid-batch). */
    static final LocalDate EARLIEST_PAID_ON = LocalDate.of(1900, 1, 1);
    static final LocalDate LATEST_PAID_ON = LocalDate.of(9999, 12, 31);

    /**
     * The rules the schema annotations cannot carry: a positive amount, a paidOn the ledger can hold, and
     * no paymentId twice. Every value that reaches an INSERT must fit its column, so a bad row is a
     * whole-batch 422 and never a 5xx that every resend repeats (class 3; review F1).
     */
    static void checkWholeBatch(List<Row> rows) {
        List<FieldError> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (new BigDecimal(row.amount()).signum() <= 0) {
                errors.add(new FieldError("/payments/" + i + "/amount", "must be greater than zero"));
            }
            if (row.paidOn().isBefore(EARLIEST_PAID_ON) || row.paidOn().isAfter(LATEST_PAID_ON)) {
                errors.add(new FieldError("/payments/" + i + "/paidOn", "must be between 1900-01-01 and 9999-12-31"));
            }
            if (!seen.add(row.paymentId())) {
                errors.add(new FieldError("/payments/" + i + "/paymentId", "repeats an earlier row in this request"));
            }
        }
        if (!errors.isEmpty()) {
            throw new Rejected(errors);
        }
    }

    private Result postOne(UUID runId, String fileName, Row row) {
        try {
            OffsetDateTime postedAt = db.sql("""
                    INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name, run_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING posted_at""")
                    .params(row.paymentId(), row.accountId(), new BigDecimal(row.amount()), row.paidOn(),
                            row.method().name(), fileName, runId)
                    .query(OffsetDateTime.class).single();
            return Result.posted(row.paymentId(), postedAt.toInstant());
        } catch (DataIntegrityViolationException e) {
            String constraint = violated(e);
            if (PAYMENT_KEY.equals(constraint)) {
                // The failed INSERT autocommitted nothing, so this read is a fresh statement.
                return Result.duplicate(row.paymentId(), original(row.paymentId()));
            }
            if (ACCOUNT_FK.equals(constraint)) {
                return Result.accountNotFound(row.paymentId());
            }
            throw e;
        }
    }

    private Original original(String paymentId) {
        return db.sql("SELECT run_id, (posted_at AT TIME ZONE 'America/New_York')::date AS posted_on"
                        + " FROM payment WHERE payment_id = ?")
                .param(paymentId)
                .query((rs, n) -> new Original(rs.getString("run_id"), rs.getObject("posted_on", LocalDate.class)))
                .single();
    }

    /** The constraint a unique (23505) or foreign-key (23503) violation names; null for anything else. */
    static String violated(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PSQLException p && p.getServerErrorMessage() != null && isIntegrity(p)) {
                return p.getServerErrorMessage().getConstraint();
            }
        }
        return null;
    }

    private static boolean isIntegrity(SQLException e) {
        return "23505".equals(e.getSQLState()) || "23503".equals(e.getSQLState());
    }
}
