package com.demoutility.payments.run;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.payments.PaymentFileJobProbe;
import com.demoutility.payments.PaymentProcessorApplication;
import com.demoutility.testsupport.ServiceDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The real application wiring, from env-style configuration only: Flyway migrates payment_ops, the job
 * processes PAYMENT_FILE against the CIS (stub), drains the outbox to Kafka and exits 0.
 */
@SpringBootTest(classes = PaymentProcessorApplication.class)
class PaymentProcessorApplicationTest {

    static StubCis cis;

    @DynamicPropertySource
    static void env(DynamicPropertyRegistry r) throws Exception {
        Harness.start();
        new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(ServiceDatabase.jdbcUrl(),
                "payment_svc", ServiceDatabase.password("payment_svc")))
                .execute("TRUNCATE quarantined_row, outbox, payment_run CASCADE");
        cis = new StubCis();
        r.add("PAYMENT_DB_URL", ServiceDatabase::jdbcUrl);
        r.add("PAYMENT_DB_PASSWORD", () -> ServiceDatabase.password("payment_svc"));
        r.add("KAFKA_BOOTSTRAP_SERVERS", Harness.KAFKA::getBootstrapServers);
        r.add("CIS_BASE_URL", cis::baseUrl);
        r.add("CIS_TOKEN_URI", () -> cis.baseUrl() + "/token");
        r.add("CIS_CLIENT_ID", () -> "payment-processor");
        r.add("CIS_CLIENT_SECRET", () -> "local-only-secret-9c1e");
        r.add("PAYMENT_FILE", () -> Harness.SAMPLES.resolve("PAY-20261204.csv").toString());
    }

    @AfterAll
    static void stop() {
        cis.close();
    }

    @Autowired
    com.demoutility.payments.PaymentFileJob job;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void theJobProcessesTheFileDrainsTheOutboxAndExitsZero() {
        assertThat(PaymentFileJobProbe.exitCode(job)).isZero();
        assertThat(jdbc.queryForObject("SELECT status || ' ' || rows_posted FROM payment_run WHERE file_name = 'PAY-20261204.csv'",
                String.class)).isEqualTo("NEEDS_REVIEW 1842");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox WHERE published_at IS NULL", Integer.class)).isZero();
    }

    /**
     * Class 4 (NIS-58): a database refusal never quotes the refused row. A test-only CHECK makes an insert
     * through the APP's own datasource fail on a marker; with logServerErrorDetail off the message names the
     * constraint and never the row ("Failing row contains (...)"). Proven by deleting the property.
     */
    @Test
    void aRefusedInsertNeverQuotesTheRow() {
        String marker = "MARKER-5821-ELM";
        JdbcTemplate owner = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
                ServiceDatabase.jdbcUrl(), "payment_svc", ServiceDatabase.password("payment_svc")));
        owner.execute("ALTER TABLE outbox ADD CONSTRAINT test_refuse_marker CHECK (payload::text NOT LIKE '%" + marker + "%')");
        try {
            org.springframework.dao.DataAccessException e = org.assertj.core.api.Assertions.catchThrowableOfType(
                    org.springframework.dao.DataAccessException.class, () -> jdbc.update(
                            "INSERT INTO outbox (id, topic, key, payload) VALUES (?, 'payments', '0000-1234-56', ?::jsonb)",
                            java.util.UUID.randomUUID(), "{\"line1\":\"" + marker + " Street\"}"));
            assertThat(e).as("the test constraint refused the row").isNotNull();
            assertThat(e.getMostSpecificCause().getMessage()).contains("test_refuse_marker").doesNotContain(marker);
            assertThat(e.getMessage()).doesNotContain(marker);
        } finally {
            owner.execute("ALTER TABLE outbox DROP CONSTRAINT test_refuse_marker");
        }
    }
}
