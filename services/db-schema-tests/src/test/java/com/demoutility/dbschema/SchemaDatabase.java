package com.demoutility.dbschema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * One Postgres 16, prepared the way Azure will be (docs/contracts/database.md, "Bootstrap"):
 *
 * <ol>
 *   <li>as the container's superuser, only: an admin role with CREATEROLE and CREATEDB but NOT superuser
 *       (Flexible Server's admin), and a database it owns;</li>
 *   <li>as that admin: the three service logins, then the real {@code local/postgres/bootstrap.sql} through
 *       psql, twice (it must be idempotent);</li>
 *   <li>as each service login: Flyway over that service's real migration and seed folders.</li>
 * </ol>
 *
 * Shared by every test class in this module (started once; Testcontainers' reaper removes it).
 */
final class SchemaDatabase {

    static final String DB = "utility";
    static final String ADMIN = "azure_admin";

    /** Login -> the schema it owns, and the service folder holding that schema's migrations. */
    static final Map<String, String> SCHEMA_OF = Map.of(
            "account_svc", "account",
            "cis_svc", "cis",
            "payment_svc", "payment_ops");
    static final Map<String, String> SERVICE_OF = Map.of(
            "account_svc", "account-service",
            "cis_svc", "mock-cis",
            "payment_svc", "payment-processor");

    /** Fresh random passwords per run: no credential literal in the repo. */
    static final Map<String, String> PASSWORD = Map.of(
            ADMIN, random(),
            "account_svc", random(),
            "cis_svc", random(),
            "payment_svc", random(),
            "intruder", random());

    /** The repository's services/ directory (Maven runs tests with the module as working directory). */
    static final Path SERVICES = Path.of("..").toAbsolutePath().normalize();
    static final Path BOOTSTRAP = SERVICES.resolveSibling("local/postgres/bootstrap.sql");

    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine")
            .withCopyFileToContainer(MountableFile.forHostPath(BOOTSTRAP), "/bootstrap.sql");

    private static boolean prepared;

    private SchemaDatabase() {}

    static synchronized void ensurePrepared() throws Exception {
        if (prepared) {
            return;
        }
        PG.start();
        try (Connection su = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword())) {
            createLogin(su, ADMIN, "CREATEROLE CREATEDB");
            createLogin(su, "intruder", "");
            try (Statement st = su.createStatement()) {
                st.execute("CREATE DATABASE utility OWNER azure_admin");
            }
        }
        try (Connection admin = connect(ADMIN)) {
            for (String login : SCHEMA_OF.keySet()) {
                createLogin(admin, login, "");
            }
        }
        runBootstrap();
        runBootstrap(); // idempotent: a second run must succeed and change nothing
        for (String login : SCHEMA_OF.keySet()) {
            migrate(login);
        }
        prepared = true;
    }

    /**
     * CREATE ROLE takes no bind parameters, so the server quotes the name and password itself
     * (format %I and %L, both bound): no value is concatenated into SQL text here.
     */
    private static void createLogin(Connection c, String login, String attributes) throws SQLException {
        String ddl;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT format('CREATE ROLE %I LOGIN ' || ? || ' PASSWORD %L', ?::text, ?::text)")) {
            ps.setString(1, attributes.matches("[A-Z ]*") ? attributes : "");
            ps.setString(2, login);
            ps.setString(3, PASSWORD.get(login));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                ddl = rs.getString(1);
            }
        }
        try (Statement st = c.createStatement()) {
            st.execute(ddl);
        }
    }

    /** The real bootstrap file, through psql, as the non-superuser admin. */
    static void runBootstrap() throws Exception {
        ExecResult r = PG.execInContainer("psql", "--no-psqlrc", "-v", "ON_ERROR_STOP=1",
                "-U", ADMIN, "-d", DB, "-f", "/bootstrap.sql");
        assertThat(r.getExitCode()).as("bootstrap.sql as %s: %s", ADMIN, r.getStderr()).isZero();
    }

    static Flyway flyway(String login) {
        String service = SERVICE_OF.get(login);
        Path resources = SERVICES.resolve(service).resolve("src/main/resources/db");
        return Flyway.configure()
                .dataSource(url(), login, PASSWORD.get(login))
                .schemas(SCHEMA_OF.get(login))
                .createSchemas(false)
                .locations("filesystem:" + resources.resolve("migration"), "filesystem:" + resources.resolve("seed"))
                .load();
    }

    static void migrate(String login) {
        flyway(login).migrate();
    }

    static String url() {
        return "jdbc:postgresql://" + PG.getHost() + ":" + PG.getMappedPort(5432) + "/" + DB;
    }

    static Connection connect(String login) throws SQLException {
        return DriverManager.getConnection(url(), login, PASSWORD.get(login));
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

    /** Asserts sql, run as login and rolled back, fails with the given SQLSTATE. */
    static void assertRefused(String login, String sql, String sqlState) {
        assertThatThrownBy(() -> inRolledBackTx(login, sql))
                .as("%s: %s", login, sql)
                .isInstanceOf(SQLException.class)
                .extracting(e -> ((SQLException) e).getSQLState())
                .isEqualTo(sqlState);
    }

    static String queryOne(String login, String sql) throws SQLException {
        try (Connection c = connect(login); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            assertThat(rs.next()).as("a row from: %s", sql).isTrue();
            return rs.getString(1);
        }
    }

    static String read(Path p) throws Exception {
        return Files.readString(p);
    }

    private static String random() {
        return "t" + UUID.randomUUID().toString().replace("-", "");
    }
}
