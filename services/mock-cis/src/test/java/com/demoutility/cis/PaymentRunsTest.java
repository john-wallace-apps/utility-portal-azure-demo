package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.testsupport.ContractOracle;
import com.demoutility.testsupport.ServiceDatabase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * The ops payment-run reads over payment_ops, on cis_svc's SELECT grant (database.md). The schema is made by
 * the Payment Processor's own V1 migration, run here as payment_svc, so the grant is the real one.
 */
class PaymentRunsTest extends MockCisTest {

    private static final ContractOracle API = ContractOracle.of("account-api.openapi.yaml");
    private static final String OLD = "00000000-0000-4000-8000-000000001101";
    private static final String NEW = "00000000-0000-4000-8000-000000001102";

    @BeforeAll
    static void paymentOps() throws Exception {
        ServiceDatabase.ensurePrepared();
        // Every payment-processor migration, in version order: the schema the processor really has (NIS-58).
        Path dir = Path.of("..", "payment-processor", "src", "main", "resources", "db", "migration");
        java.util.List<Path> migrations;
        try (var files = Files.list(dir)) {
            migrations = files.filter(p -> p.getFileName().toString().matches("V[0-9]+__.*\\.sql"))
                    .sorted(java.util.Comparator.comparingInt(p -> Integer.parseInt(
                            p.getFileName().toString().substring(1, p.getFileName().toString().indexOf("__")))))
                    .toList();
        }
        try (Connection c = ServiceDatabase.connect("payment_svc"); Statement st = c.createStatement()) {
            boolean exists;
            try (var rs = st.executeQuery("SELECT to_regclass('payment_ops.payment_run') IS NOT NULL")) {
                rs.next();
                exists = rs.getBoolean(1);
            }
            if (!exists) {
                st.execute("SET search_path = payment_ops");
                for (Path m : migrations) {
                    st.execute(Files.readString(m));
                }
            }
            st.execute("DELETE FROM payment_ops.quarantined_row WHERE run_id IN ('" + OLD + "', '" + NEW + "')");
            st.execute("DELETE FROM payment_ops.payment_run WHERE run_id IN ('" + OLD + "', '" + NEW + "')");
            st.execute("""
                    INSERT INTO payment_ops.payment_run (run_id, file_name, received_at, started_at, finished_at, status,
                        rows_total, rows_posted, rows_quarantined, amount_posted)
                    VALUES ('%s', 'PAY-TEST-1.csv', '2026-12-01T07:00:00Z', '2026-12-01T07:00:01Z', '2026-12-01T07:00:30Z',
                        'NEEDS_REVIEW', 3, 2, 1, 150.5),
                           ('%s', 'PAY-TEST-2.csv', '2026-12-02T07:00:00Z', '2026-12-02T07:00:01Z', null, 'RUNNING',
                        null, 0, null, 0)""".formatted(OLD, NEW));
            st.execute("""
                    INSERT INTO payment_ops.quarantined_row (run_id, row_number, raw, account_id, amount_raw, reason_code,
                        detail)
                    VALUES ('%s', 2, 'raw', '0000-9981-02', '54.10', 'ACCOUNT_NOT_FOUND', null)"""
                    .formatted(OLD));
        }
    }

    private static String ops() {
        return IDP.token(USER, "ops-admin");
    }

    @Test
    void runsNewestFirstWithMoneyAsTwoPlaces() {
        ResponseEntity<String> r = get("/api/ops/payment-runs?limit=50", ops());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("GET", "/ops/payment-runs", 200, r.getBody());
        assertThat(r.getBody().indexOf(NEW)).isLessThan(r.getBody().indexOf(OLD)).isNotNegative();
        assertThat(r.getBody()).contains("\"postedAmount\":\"150.50\"").contains("\"rowsTotal\":null");
        assertThat(get("/api/ops/payment-runs?limit=1", ops()).getBody()).doesNotContain(OLD);
    }

    @Test
    void quarantinedRowsOfARun() {
        ResponseEntity<String> r = get("/api/ops/payment-runs/" + OLD + "/quarantine", ops());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        API.assertConforms("GET", "/ops/payment-runs/{runId}/quarantine", 200, r.getBody());
        assertThat(r.getBody()).contains("\"rowNumber\":2").contains("ACCOUNT_NOT_FOUND").doesNotContain("\"raw\"");
    }

    /** AC #10: a run id that is not a uuid is 404, never 500; so is an unknown one. */
    @Test
    void aMalformedOrUnknownRunIs404() {
        for (String id : new String[] {"not-a-uuid", "1-1-1-1-1", "00000000-0000-4000-8000-00000000999z",
                "00000000-0000-4000-8000-000000009999"}) {
            assertThat(get("/api/ops/payment-runs/" + id + "/quarantine", ops()).getStatusCode().value()).as(id).isEqualTo(404);
        }
    }
}
