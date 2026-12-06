package com.demoutility.testsupport;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * One Postgres 16 per test JVM, prepared the way Azure will be (docs/contracts/database.md, "Bootstrap"),
 * shared by the services' tests and db-schema-tests (NIS-40), so the test bootstrap has one holder:
 *
 * <ol>
 *   <li>as the container's superuser, only: an admin role with CREATEROLE and CREATEDB but NOT superuser
 *       (Flexible Server's admin), a database it owns, and any extra logins a test asks for;</li>
 *   <li>as that admin: the three service logins, then the real {@code local/postgres/bootstrap.sql}
 *       through psql.</li>
 * </ol>
 *
 * Migrations are NOT run here: the service under test runs its own Flyway at startup, as it will in
 * Azure. Passwords are random per run, so no credential literal is in the repo.
 */
public final class ServiceDatabase {

    public static final String DB = "utility";
    public static final String ADMIN = "azure_admin";
    public static final List<String> SERVICE_LOGINS = List.of("account_svc", "cis_svc", "payment_svc");

    /** The repository's services/ directory (Maven runs tests with the module as working directory). */
    private static final Path BOOTSTRAP =
            Path.of("..").toAbsolutePath().normalize().resolveSibling("local/postgres/bootstrap.sql");

    private static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine")
            .withCopyFileToContainer(MountableFile.forHostPath(BOOTSTRAP), "/bootstrap.sql");
    private static final Map<String, String> PASSWORD = new LinkedHashMap<>();
    private static boolean prepared;
    /** The first preparation's failure, rethrown on every later call so each class reports the real cause. */
    private static IllegalStateException firstFailure;

    private ServiceDatabase() {}

    /**
     * Starts and prepares the database once; extraLogins (no attributes) are created on the first call. A
     * later call naming a login the first call did not create fails, rather than leaving a test to connect
     * with no password. A failed first preparation is rethrown, unchanged, by every later call.
     */
    public static synchronized void ensurePrepared(String... extraLogins) {
        if (firstFailure != null) {
            throw firstFailure;
        }
        if (prepared) {
            for (String extra : extraLogins) {
                if (!PASSWORD.containsKey(extra)) {
                    throw new IllegalStateException("Login " + extra
                            + " was not created: extra logins must be named on the first ensurePrepared call");
                }
            }
            return;
        }
        try {
            PG.start();
            try (Connection su = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword())) {
                createLogin(su, ADMIN, "CREATEROLE CREATEDB");
                for (String extra : extraLogins) {
                    createLogin(su, extra, "");
                }
                try (Statement st = su.createStatement()) {
                    st.execute("CREATE DATABASE " + DB + " OWNER " + ADMIN);
                }
            }
            try (Connection admin = connect(ADMIN)) {
                for (String login : SERVICE_LOGINS) {
                    createLogin(admin, login, "");
                }
            }
            runBootstrap();
            prepared = true;
        } catch (Exception e) {
            firstFailure = new IllegalStateException("Could not prepare the test database", e);
            throw firstFailure;
        }
    }

    /**
     * Runs the real {@code local/postgres/bootstrap.sql} through psql as the non-superuser admin. Preparation
     * runs it once; db-schema-tests runs it again to prove it is idempotent.
     */
    public static void runBootstrap() throws Exception {
        ExecResult r = PG.execInContainer("psql", "--no-psqlrc", "-v", "ON_ERROR_STOP=1",
                "-U", ADMIN, "-d", DB, "-f", "/bootstrap.sql");
        if (r.getExitCode() != 0) {
            throw new IllegalStateException("bootstrap.sql as " + ADMIN + " failed: " + r.getStderr());
        }
    }

    public static String jdbcUrl() {
        return "jdbc:postgresql://" + PG.getHost() + ":" + PG.getMappedPort(5432) + "/" + DB;
    }

    public static String password(String login) {
        return PASSWORD.get(login);
    }

    public static Connection connect(String login) throws SQLException {
        return DriverManager.getConnection(jdbcUrl(), login, password(login));
    }

    /**
     * CREATE ROLE takes no bind parameters, so the server quotes the name and password itself (format %I
     * and %L, both bound): no value is concatenated into SQL text here.
     */
    private static void createLogin(Connection c, String login, String attributes) throws SQLException {
        PASSWORD.put(login, "t" + UUID.randomUUID().toString().replace("-", ""));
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
}
