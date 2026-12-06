package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Class 4 (NIS-58): a database refusal never quotes the refused row. The Postgres driver puts the server's
 * Detail ("Failing row contains (...)") in the SQLException message unless logServerErrorDetail is off, and
 * that message reaches logs and dead-letter headers. A test-only CHECK makes an insert through the APP's
 * own datasource fail on a marker; the message must name the constraint and never the marker. Proven by
 * deleting the property from application.yml.
 */
class DriverDetailTest extends AccountServiceTest {

    private static final String MARKER = "MARKER-5820-ASH";

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aRefusedInsertNeverQuotesTheRow() throws Exception {
        exec("ALTER TABLE outbox ADD CONSTRAINT test_refuse_marker CHECK (payload::text NOT LIKE '%" + MARKER + "%')");
        try {
            DataAccessException e = catchThrowableOfType(DataAccessException.class, () -> jdbc.update(
                    "INSERT INTO outbox (id, topic, key, payload) VALUES (?, 'service-requests', ?, ?::jsonb)",
                    UUID.randomUUID(), A, "{\"line1\":\"" + MARKER + " Street\"}"));
            assertThat(e).as("the test constraint refused the row").isNotNull();
            assertThat(e.getMostSpecificCause().getMessage()).contains("test_refuse_marker").doesNotContain(MARKER);
            assertThat(e.getMessage()).doesNotContain(MARKER);
        } finally {
            exec("ALTER TABLE outbox DROP CONSTRAINT test_refuse_marker");
        }
    }
}
