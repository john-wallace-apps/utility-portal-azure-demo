package com.demoutility.cis.ops;

import com.demoutility.cis.web.NotFound;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The ops console's payment-file runs, read from payment_ops (the Payment Processor's schema), on the one
 * grant database.md gives cis_svc there: SELECT on payment_run and quarantined_row. Read-only.
 */
@RestController
@RequestMapping("/api/ops/payment-runs")
public class PaymentRunsController {

    private final JdbcTemplate jdbc;

    public PaymentRunsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Newest first. */
    @GetMapping
    public List<Map<String, Object>> runs(@RequestParam(required = false) String limit) {
        return jdbc.query("""
                SELECT run_id, file_name, received_at, started_at, finished_at, status, status_reason, rows_total,
                       rows_posted, rows_quarantined, amount_posted
                FROM payment_ops.payment_run ORDER BY received_at DESC, run_id LIMIT ?""",
                PaymentRunsController::run, OpsController.limit(limit));
    }

    /** By row number. A malformed or unknown run id is 404 (AC #10: never a 500 from the uuid cast). */
    @GetMapping("/{runId}/quarantine")
    public List<Map<String, Object>> quarantine(@PathVariable String runId) {
        UUID id;
        try {
            id = UUID.fromString(runId);
        } catch (IllegalArgumentException e) {
            throw new NotFound();
        }
        if (!id.toString().equalsIgnoreCase(runId)) {
            throw new NotFound(); // UUID.fromString accepts short forms like 1-1-1-1-1
        }
        Integer runs = jdbc.queryForObject("SELECT count(*) FROM payment_ops.payment_run WHERE run_id = ?", Integer.class, id);
        if (runs == null || runs == 0) {
            throw new NotFound();
        }
        return jdbc.query("""
                SELECT row_number, account_id, amount_raw, reason_code, detail FROM payment_ops.quarantined_row
                WHERE run_id = ? ORDER BY row_number""", (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rowNumber", rs.getInt(1));
            m.put("accountId", rs.getString(2));
            m.put("amountRaw", rs.getString(3));
            m.put("reasonCode", rs.getString(4));
            m.put("detail", rs.getString(5));
            return m;
        }, id);
    }

    private static Map<String, Object> run(ResultSet rs, int i) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("runId", rs.getString(1));
        m.put("fileName", rs.getString(2));
        m.put("receivedAt", ts(rs, 3));
        m.put("startedAt", ts(rs, 4));
        m.put("finishedAt", ts(rs, 5));
        m.put("status", rs.getString(6));
        m.put("statusReason", rs.getString(7));
        m.put("rowsTotal", (Integer) rs.getObject(8));
        m.put("rowsPosted", rs.getInt(9));
        m.put("rowsQuarantined", (Integer) rs.getObject(10));
        BigDecimal amount = rs.getBigDecimal(11);
        m.put("postedAmount", (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        return m;
    }

    private static String ts(ResultSet rs, int col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant().toString();
    }
}
