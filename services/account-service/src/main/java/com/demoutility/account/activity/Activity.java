package com.demoutility.account.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The Overview feed (account-api ActivityItem, database.md activity): data only, the portal owns every
 * display string. Read for the token's account only (class 2). Request rows are written by
 * ServiceRequestStore with each status change; payment rows here, from payment.posted.v1; bill rows come
 * from the seed (there is no bill event).
 */
@Component
public class Activity {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public Activity(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** One row per payment (activity_one_per_object): a re-delivered event finds it there. */
    public void payment(String accountId, String paymentId, BigDecimal amount, String fileName, Instant postedAt) {
        jdbc.update("""
                INSERT INTO activity (account_id, kind, payment_id, amount, file_name, occurred_at)
                VALUES (?, 'PAYMENT', ?, ?, ?, ?)
                ON CONFLICT ON CONSTRAINT activity_one_per_object DO NOTHING""",
                accountId, paymentId, amount, fileName, Timestamp.from(postedAt));
    }

    /** The account's newest {@code limit} items, newest first. */
    public ArrayNode feed(String accountId, int limit) {
        ArrayNode items = json.createArrayNode();
        jdbc.query("""
                SELECT kind, request_id, request_type, request_status, payment_id, statement_id, amount, file_name,
                       statement_month, occurred_at
                  FROM activity WHERE account_id = ? ORDER BY occurred_at DESC, id DESC LIMIT ?""",
                rs -> {
                    String kind = rs.getString("kind");
                    ObjectNode item = items.addObject().put("kind", kind);
                    switch (kind) {
                        case "REQUEST" -> item.put("requestId", rs.getString("request_id"))
                                .put("requestType", rs.getString("request_type"))
                                .put("status", rs.getString("request_status"));
                        case "PAYMENT" -> item.put("paymentId", rs.getString("payment_id"))
                                .put("amount", money(rs.getBigDecimal("amount")))
                                .put("fileName", rs.getString("file_name"));
                        default -> item.put("statementId", rs.getString("statement_id"))
                                .put("amount", money(rs.getBigDecimal("amount")))
                                .put("statementMonth", rs.getString("statement_month"));
                    }
                    item.put("occurredAt", rs.getTimestamp("occurred_at").toInstant().toString());
                }, accountId, limit);
        return items;
    }

    /** Money is a decimal string with two places, never a float (account-api Money). */
    private static String money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
