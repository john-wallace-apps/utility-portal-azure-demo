package com.demoutility.dbschema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.demoutility.testsupport.ServiceDatabase;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/**
 * The schema tests' layer over test-support's {@link ServiceDatabase}, which alone prepares the database the
 * way Azure will be (container, non-superuser admin, service logins, the real bootstrap.sql). On top of it:
 *
 * <ol>
 *   <li>an {@code intruder} login with no grants, for the refusal tests;</li>
 *   <li>bootstrap.sql run a second time (it must be idempotent);</li>
 *   <li>as each service login: Flyway over that service's real migration and seed folders.</li>
 * </ol>
 *
 * Shared by every test class in this module (prepared once; Testcontainers' reaper removes it).
 */
final class SchemaFixture {

    static final String ADMIN = ServiceDatabase.ADMIN;
    static final String INTRUDER = "intruder";

    /** Login -> the schema it owns, and the service folder holding that schema's migrations. */
    static final Map<String, String> SCHEMA_OF = Map.of(
            "account_svc", "account",
            "cis_svc", "cis",
            "payment_svc", "payment_ops");
    static final Map<String, String> SERVICE_OF = Map.of(
            "account_svc", "account-service",
            "cis_svc", "mock-cis",
            "payment_svc", "payment-processor");

    /** The repository's services/ directory (Maven runs tests with the module as working directory). */
    static final Path SERVICES = Path.of("..").toAbsolutePath().normalize();

    private static boolean prepared;

    private SchemaFixture() {}

    static synchronized void ensurePrepared() throws Exception {
        if (prepared) {
            return;
        }
        ServiceDatabase.ensurePrepared(INTRUDER);
        ServiceDatabase.runBootstrap(); // idempotent: a second run must succeed and change nothing
        for (String login : SCHEMA_OF.keySet()) {
            flyway(login).migrate();
        }
        prepared = true;
    }

    static Flyway flyway(String login) {
        Path resources = SERVICES.resolve(SERVICE_OF.get(login)).resolve("src/main/resources/db");
        return Flyway.configure()
                .dataSource(ServiceDatabase.jdbcUrl(), login, ServiceDatabase.password(login))
                .schemas(SCHEMA_OF.get(login))
                .createSchemas(false)
                .locations("filesystem:" + resources.resolve("migration"), "filesystem:" + resources.resolve("seed"))
                .load();
    }

    static Connection connect(String login) throws SQLException {
        return ServiceDatabase.connect(login);
    }

    /** Runs sql as login inside a transaction that is always rolled back. */
    static void inRolledBackTx(String login, String sql) throws SQLException {
        try (Connection c = connect(login)) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                st.execute(sql);
            } finally {
                c.rollback();
            }
        }
    }

    /** A refusal with no guard to name, e.g. permission denied (42501). An integrity violation must name its guard. */
    static void assertRefused(String login, String sql, String sqlState) {
        assertThat(sqlState).as("an integrity violation (class 23) names its guard").doesNotStartWith("23");
        assertRefused(login, sql, sqlState, null);
    }

    /**
     * Asserts sql, run as login and rolled back, fails with the given SQLSTATE on the named guard: the
     * constraint for a CHECK, UNIQUE or FK violation, the column for NOT NULL. Naming the guard keeps a
     * test from passing because some OTHER check refused its row (NIS-37), so deleting a guard fails its
     * own test.
     */
    static void assertRefused(String login, String sql, String sqlState, String guard) {
        assertThatThrownBy(() -> inRolledBackTx(login, sql))
                .as("%s: %s", login, sql)
                .isInstanceOf(PSQLException.class)
                .satisfies(e -> {
                    PSQLException p = (PSQLException) e;
                    ServerErrorMessage m = p.getServerErrorMessage();
                    String named = m == null ? null : (m.getConstraint() != null ? m.getConstraint() : m.getColumn());
                    assertThat(p.getSQLState() + " on " + named).as(p.getMessage()).isEqualTo(sqlState + " on " + guard);
                });
    }

    static String queryOne(String login, String sql) throws SQLException {
        try (Connection c = connect(login); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            assertThat(rs.next()).as("a row from: %s", sql).isTrue();
            return rs.getString(1);
        }
    }
}
