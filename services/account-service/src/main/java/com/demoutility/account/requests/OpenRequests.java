package com.demoutility.account.requests;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The summary's request half: how many of the account's requests are open, and the newest one.
 * Scoped by a bound account id (class 2 and 4: one account's requests never count for another).
 */
@Component
public class OpenRequests {

    /**
     * "Open" means not yet decided: everything except these. The one definition, next to the status
     * machine NIS-14 builds (database.md's status check).
     */
    public static final String CLOSED_STATUSES = "'CONFIRMED', 'REJECTED'";

    /** newestId and newestType are null when nothing is open. */
    public record Open(int count, String newestId, String newestType) {}

    private static final String SQL = """
            SELECT count(*) OVER () AS open_count, id, type
              FROM account.service_request
             WHERE account_id = ? AND status NOT IN (%s)
             ORDER BY created_at DESC, id DESC
             LIMIT 1""".formatted(CLOSED_STATUSES);

    private final JdbcTemplate jdbc;

    public OpenRequests(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Open of(String accountId) {
        return jdbc.query(SQL, rs -> rs.next()
                ? new Open(rs.getInt("open_count"), rs.getString("id"), rs.getString("type"))
                : new Open(0, null, null), accountId);
    }
}
