package com.demoutility.dbschema;

import static com.demoutility.dbschema.SchemaFixture.SERVICES;
import static com.demoutility.dbschema.SchemaFixture.connect;
import static com.demoutility.dbschema.SchemaFixture.queryOne;
import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.testsupport.ContractOracle;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The seed matches the design and the pinned values other cards read (mock-cis seed header). */
class SeedTest {

    @BeforeAll
    static void prepare() throws Exception {
        SchemaFixture.ensurePrepared();
    }

    @Test
    void fiftyAccountsWithFourStatementsEach() throws Exception {
        assertThat(queryOne("cis_svc", "SELECT count(*) FROM customer_account")).isEqualTo("50");
        assertThat(queryOne("cis_svc", "SELECT count(*) FROM statement")).isEqualTo("200");
        assertThat(queryOne("cis_svc", "SELECT count(*) FROM service_address")).isEqualTo("50");
    }

    @Test
    void theDemoStatementsAreTheDesigns() throws Exception {
        assertThat(queryOne("cis_svc", """
                SELECT string_agg(statement_month || ' ' || amount || ' ' || period_start || '..' || period_end
                                  || ' issued ' || issued_on || ' due ' || due_date, '; ' ORDER BY statement_month)
                FROM statement WHERE account_id = '0000-1234-56'"""))
                .isEqualTo("2026-08 58.12 2026-07-30..2026-08-28 issued 2026-08-30 due 2026-09-18; "
                        + "2026-09 64.85 2026-08-29..2026-09-28 issued 2026-09-30 due 2026-10-18; "
                        + "2026-10 96.20 2026-09-29..2026-10-28 issued 2026-10-30 due 2026-11-18; "
                        + "2026-11 128.47 2026-10-29..2026-11-26 issued 2026-11-28 due 2026-12-18");
    }

    @Test
    void thePinnedPaymentsArePosted() throws Exception {
        assertThat(queryOne("cis_svc", """
                SELECT string_agg(payment_id || ' ' || account_id || ' ' || amount || ' ' || paid_on || ' '
                                  || (posted_at AT TIME ZONE 'America/New_York')::date || ' ' || file_name,
                                  '; ' ORDER BY payment_id)
                FROM payment"""))
                .isEqualTo("BANK-20261002-000117 0000-1234-56 58.12 2026-10-01 2026-10-02 PAY-20261002.csv; "
                        + "BANK-20261103-000117 0000-1234-56 64.85 2026-11-02 2026-11-03 PAY-20261103.csv; "
                        + "BANK-20261202-000117 0000-1234-56 96.20 2026-12-01 2026-12-02 PAY-20261202.csv; "
                        + "BANK-20261203-000877 0000-4410-77 120.00 2026-12-02 2026-12-03 PAY-20261203.csv");
    }

    /** The ledger rule (John, 2026-12-05): all statements minus all posted payments. */
    @Test
    void theDemoOwesTheDesignsAmount() throws Exception {
        assertThat(queryOne("cis_svc", """
                SELECT (SELECT sum(amount) FROM statement WHERE account_id = '0000-1234-56')
                     - (SELECT coalesce(sum(amount), 0) FROM payment WHERE account_id = '0000-1234-56')"""))
                .isEqualTo("128.47");
    }

    @Test
    void theAccountsNis7NeedsAreThereOrAbsent() throws Exception {
        assertThat(queryOne("cis_svc", """
                SELECT string_agg(id, ',' ORDER BY id) FROM customer_account
                WHERE id IN ('0000-1234-56', '0000-4410-77', '0000-2307-15', '0000-9981-02')"""))
                .isEqualTo("0000-1234-56,0000-2307-15,0000-4410-77");
    }

    @Test
    void theDemoCustomerIsGreetedByGivenName() throws Exception {
        assertThat(queryOne("cis_svc", "SELECT given_name FROM customer_account WHERE id = '0000-1234-56'"))
                .isEqualTo("Jordan");
        assertThat(queryOne("cis_svc", "SELECT decided_by || ' ' || cis_order_number FROM work_item WHERE request_id = 'SR-10311'"))
                .isEqualTo("AUTO CIS-771093");
    }

    /**
     * NIS-37: the demo's seeded request conforms to the API that serves it. The account copy is served as
     * ServiceRequest.details, the CIS copy as WorkItem.details (both a NewStartRequest), and the
     * correlationId on the Status page is 32 hex like every live request's.
     */
    @Test
    void theSeededRequestConformsToTheApi() throws Exception {
        ContractOracle api = ContractOracle.of("account-api.openapi.yaml");
        assertThat(api.errorsAgainstSchema("NewStartRequest",
                queryOne("account_svc", "SELECT payload::text FROM service_request WHERE id = 'SR-10311'")))
                .as("account SR-10311 payload").isEmpty();
        assertThat(api.errorsAgainstSchema("NewStartRequest",
                queryOne("cis_svc", "SELECT payload::text FROM work_item WHERE request_id = 'SR-10311'")))
                .as("cis SR-10311 payload").isEmpty();
        assertThat(queryOne("account_svc", "SELECT correlation_id FROM service_request WHERE id = 'SR-10311'"))
                .matches("^[0-9a-f]{32}$");
    }

    @Test
    void theDemoAddressIsTheDesigns() throws Exception {
        assertThat(queryOne("cis_svc", """
                SELECT id || ' ' || line1 || ', ' || city || ' ' || state || ' ' || postal_code || ' ' || service
                FROM service_address WHERE account_id = '0000-1234-56'"""))
                .isEqualTo("SA-0001 42 Elm Street, Columbus OH 43215 GAS");
        assertThat(queryOne("cis_svc", "SELECT string_agg(postal_code, ',' ORDER BY postal_code) FROM serviceable_area"))
                .isEqualTo("43023,43054,43215");
    }

    @Test
    void autoConfirmStartsOff() throws Exception {
        assertThat(queryOne("cis_svc", "SELECT string_agg(key || '=' || value, ',' ORDER BY key) FROM ops_setting"))
                .isEqualTo("auto_confirm=false,auto_confirm_delay_seconds=10");
    }

    @Test
    void theRunHistoryIsTheOpsScreens() throws Exception {
        assertThat(queryOne("payment_svc", """
                SELECT string_agg(file_name || ' ' || status || ' ' || coalesce(rows_total::text, '-') || '/'
                                  || coalesce(rows_posted::text, '-') || '/' || coalesce(rows_quarantined::text, '-'),
                                  '; ' ORDER BY file_name)
                FROM payment_run"""))
                .isEqualTo("PAY-20261201.csv REJECTED -/0/-; PAY-20261202.csv POSTED 1977/1977/0; "
                        + "PAY-20261203.csv POSTED 1611/1611/0");
    }

    /** Every seeded payment that names a run points at a seeded run of the same file. */
    @Test
    void seededPaymentsPointAtTheirRuns() throws Exception {
        List<String> payments = rows("cis_svc",
                "SELECT run_id || ' ' || file_name FROM payment WHERE run_id IS NOT NULL ORDER BY 1");
        List<String> runs = rows("payment_svc", "SELECT run_id || ' ' || file_name FROM payment_run ORDER BY 1");
        assertThat(runs).containsAll(payments);
    }

    @Test
    void theAccountSeedNamesOnlyCisAccounts() throws Exception {
        List<String> accountIds = rows("account_svc", """
                SELECT account_id FROM service_request UNION SELECT account_id FROM activity ORDER BY 1""");
        List<String> cisIds = rows("cis_svc", "SELECT id FROM customer_account ORDER BY 1");
        assertThat(accountIds).isNotEmpty();
        assertThat(cisIds).containsAll(accountIds);
    }

    @Test
    void theFeedHoldsTheDesignsThreeItemsAndNoOpenRequest() throws Exception {
        assertThat(queryOne("account_svc",
                "SELECT string_agg(kind, ',' ORDER BY occurred_at) FROM activity WHERE account_id = '0000-1234-56'"))
                .isEqualTo("REQUEST,BILL,PAYMENT");
        assertThat(queryOne("account_svc",
                "SELECT count(*) FROM service_request WHERE status NOT IN ('CONFIRMED', 'REJECTED')"))
                .isEqualTo("0");
    }

    @Test
    void noRealLookingEmail() throws Exception {
        assertThat(queryOne("cis_svc", "SELECT count(*) FROM customer_account WHERE email NOT LIKE '%@example.com'"))
                .isEqualTo("0");
    }

    /** Re-running a seed file changes nothing (idempotent, so a checksum change can re-apply it safely). */
    @ParameterizedTest
    @ValueSource(strings = {"account_svc", "cis_svc", "payment_svc"})
    void reapplyingTheSeedChangesNothing(String login) throws Exception {
        String schema = SchemaFixture.SCHEMA_OF.get(login);
        String count = """
                SELECT string_agg(c, ',' ORDER BY c) FROM (
                  SELECT table_name || '=' || (xpath('/row/n/text()',
                         query_to_xml(format('SELECT count(*) AS n FROM %%I.%%I', table_schema, table_name), false, true, '')))[1]::text AS c
                  FROM information_schema.tables WHERE table_schema = '%s' AND table_name <> 'flyway_schema_history') t"""
                .formatted(schema);
        String before = queryOne(login, count);
        String seed = Files.readString(SERVICES.resolve(SchemaFixture.SERVICE_OF.get(login))
                .resolve("src/main/resources/db/seed/R__seed.sql"));
        try (Connection c = connect(login); Statement st = c.createStatement()) {
            st.execute("SET search_path TO " + schema);
            st.execute(seed);
        }
        assertThat(queryOne(login, count)).isEqualTo(before);
    }

    private static List<String> rows(String login, String sql) throws Exception {
        List<String> out = new ArrayList<>();
        try (Connection c = connect(login); Statement st = c.createStatement(); var rs = st.executeQuery(sql)) {
            while (rs.next()) {
                out.add(rs.getString(1));
            }
        }
        return out;
    }
}
