package com.demoutility.dbschema;

import static com.demoutility.dbschema.SchemaFixture.ADMIN;
import static com.demoutility.dbschema.SchemaFixture.SCHEMA_OF;
import static com.demoutility.dbschema.SchemaFixture.assertRefused;
import static com.demoutility.dbschema.SchemaFixture.connect;
import static com.demoutility.dbschema.SchemaFixture.inRolledBackTx;
import static com.demoutility.dbschema.SchemaFixture.queryOne;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * ADR-005's least privilege, as a matrix: each login may read, write and create only in its own schema.
 * The one exception is cis_svc reading payment_ops.payment_run and quarantined_row (the ops console).
 * Guards proven by deletion: see the card.
 */
class GrantsTest {

    private static final String DENIED = "42501"; // insufficient_privilege

    @BeforeAll
    static void prepare() throws Exception {
        SchemaFixture.ensurePrepared();
    }

    static Stream<Arguments> loginBySchema() {
        List<String> logins = List.of("account_svc", "cis_svc", "payment_svc");
        List<String> schemas = List.of("account", "cis", "payment_ops");
        return logins.stream().flatMap(l -> schemas.stream().map(s -> Arguments.of(l, s)));
    }

    /** processed_event exists in every schema, so one probe table covers the whole matrix. */
    @ParameterizedTest(name = "{0} on {1}")
    @MethodSource("loginBySchema")
    void eachLoginReadsWritesAndCreatesOnlyInItsOwnSchema(String login, String schema) throws Exception {
        boolean owner = SCHEMA_OF.get(login).equals(schema);
        String select = "SELECT count(*) FROM " + schema + ".processed_event";
        String insert = "INSERT INTO " + schema + ".processed_event (consumer, event_id) VALUES ('probe', gen_random_uuid())";
        String create = "CREATE TABLE " + schema + ".probe (x int)";
        for (String sql : List.of(select, insert, create)) {
            if (owner) {
                assertThatCode(() -> inRolledBackTx(login, sql)).as("%s: %s", login, sql).doesNotThrowAnyException();
            } else {
                assertRefused(login, sql, DENIED);
            }
        }
    }

    /**
     * Every privilege any service login holds outside its own schema, read from the catalog, over every
     * table, sequence and schema (not one probe table). A later grant on any table, such as
     * cis.customer_account or cis.payment, makes this fail.
     */
    @Test
    void theOnlyCrossSchemaRightsAreCisReadingTheTwoRunTables() throws Exception {
        String crossRights = queryOne(ADMIN, """
                WITH login(rolname, own) AS (VALUES ('account_svc', 'account'), ('cis_svc', 'cis'),
                                                    ('payment_svc', 'payment_ops')),
                     rel AS (SELECT n.nspname, c.relname, c.oid, c.relkind FROM pg_class c
                             JOIN pg_namespace n ON n.oid = c.relnamespace
                             WHERE n.nspname IN ('account', 'cis', 'payment_ops') AND c.relkind IN ('r', 'p', 'v', 'm', 'f', 'S')),
                     table_priv(p) AS (VALUES ('SELECT'), ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE'),
                                              ('REFERENCES'), ('TRIGGER')),
                     schema_priv(p) AS (VALUES ('USAGE'), ('CREATE'))
                SELECT coalesce(string_agg(r, ', ' ORDER BY r), '') FROM (
                  SELECT l.rolname || ' ' || tp.p || ' ' || rel.nspname || '.' || rel.relname AS r
                  FROM login l CROSS JOIN rel CROSS JOIN table_priv tp
                  WHERE rel.nspname <> l.own AND rel.relkind <> 'S' AND has_table_privilege(l.rolname, rel.oid, tp.p)
                  UNION ALL
                  -- A grant on some columns only (NIS-6 F3), which has_table_privilege does not see.
                  SELECT l.rolname || ' ' || cp.p || ' (columns) ' || rel.nspname || '.' || rel.relname
                  FROM login l CROSS JOIN rel CROSS JOIN (VALUES ('SELECT'), ('INSERT'), ('UPDATE'), ('REFERENCES')) cp(p)
                  WHERE rel.nspname <> l.own AND rel.relkind <> 'S' AND has_any_column_privilege(l.rolname, rel.oid, cp.p)
                    AND NOT has_table_privilege(l.rolname, rel.oid, cp.p)
                  UNION ALL
                  SELECT l.rolname || ' ' || sp.p || ' ' || rel.nspname || '.' || rel.relname
                  FROM login l CROSS JOIN rel CROSS JOIN (VALUES ('USAGE'), ('SELECT'), ('UPDATE')) sp(p)
                  WHERE rel.nspname <> l.own AND rel.relkind = 'S' AND has_sequence_privilege(l.rolname, rel.oid, sp.p)
                  UNION ALL
                  SELECT l.rolname || ' ' || sp.p || ' schema ' || n.nspname
                  FROM login l CROSS JOIN pg_namespace n CROSS JOIN schema_priv sp
                  WHERE n.nspname IN ('account', 'cis', 'payment_ops') AND n.nspname <> l.own
                    AND has_schema_privilege(l.rolname, n.oid, sp.p)) x""");
        assertThat(crossRights).isEqualTo("cis_svc SELECT payment_ops.payment_run, "
                + "cis_svc SELECT payment_ops.quarantined_row, cis_svc USAGE schema payment_ops");
    }

    /**
     * has_*_privilege sees only rights a login holds or inherits, never a role it may SET ROLE to. So no
     * service login may be a member of any role at all: `GRANT cis_svc TO account_svc WITH SET TRUE`
     * would let the Account Service SET ROLE and read cis.customer_account.
     */
    @Test
    void noServiceLoginIsAMemberOfAnyRole() throws Exception {
        assertThat(queryOne(ADMIN, """
                SELECT coalesce(string_agg(pg_get_userbyid(member) || ' in ' || pg_get_userbyid(roleid), ', '), '')
                FROM pg_auth_members
                WHERE pg_get_userbyid(member) IN ('account_svc', 'cis_svc', 'payment_svc')"""))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"payment_run", "quarantined_row"})
    void cisReadsTheRunTablesButCannotChangeThem(String table) throws Exception {
        assertThatCode(() -> inRolledBackTx("cis_svc", "SELECT count(*) FROM payment_ops." + table))
                .doesNotThrowAnyException();
        assertRefused("cis_svc", "DELETE FROM payment_ops." + table, DENIED);
        assertRefused("cis_svc", "UPDATE payment_ops." + table + " SET run_id = run_id", DENIED);
    }

    @Test
    void cisCannotInsertARun() {
        assertRefused("cis_svc", """
                INSERT INTO payment_ops.payment_run (run_id, file_name, received_at, status)
                VALUES (gen_random_uuid(), 'PAY-29991231.csv', now(), 'RUNNING')""", DENIED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"outbox", "flyway_schema_history"})
    void cisSeesNothingElseInPaymentOps(String table) {
        assertRefused("cis_svc", "SELECT count(*) FROM payment_ops." + table, DENIED);
    }

    /** None of the service logins (nor the bootstrap's admin) is a superuser or can mint roles. */
    @ParameterizedTest
    @ValueSource(strings = {"account_svc", "cis_svc", "payment_svc"})
    void serviceLoginsHoldNoRoleAttributes(String login) throws Exception {
        String attrs = queryOne(ADMIN, "SELECT concat_ws(',', rolsuper, rolcreatedb, rolcreaterole, rolbypassrls, rolinherit)"
                + " FROM pg_roles WHERE rolname = '" + login + "'");
        assertThat(attrs).isEqualTo("f,f,f,f,t");
    }

    @Test
    void theBootstrapAdminIsNotASuperuser() throws Exception {
        assertThat(queryOne(ADMIN, "SELECT rolsuper FROM pg_roles WHERE rolname = current_user")).isEqualTo("f");
    }

    /** The bootstrap grants itself SET on the service roles, never INHERIT: it gains none of their rights. */
    @Test
    void theBootstrapAdminDoesNotInheritServiceRights() {
        assertRefused(ADMIN, "SELECT count(*) FROM cis.customer_account", DENIED);
    }

    /** REVOKE ALL ON DATABASE ... FROM PUBLIC: a login that is not a service cannot even connect. */
    @Test
    void anyOtherLoginCannotConnect() {
        assertThatThrownBy(() -> connect("intruder").close())
                .isInstanceOf(SQLException.class)
                .extracting(e -> ((SQLException) e).getSQLState())
                .isEqualTo(DENIED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"account_svc", "cis_svc", "payment_svc"})
    void eachLoginLandsInItsOwnSchema(String login) throws Exception {
        assertThat(queryOne(login, "SELECT current_schema()")).isEqualTo(SCHEMA_OF.get(login));
    }

    @Test
    void eachSchemaIsOwnedByItsLogin() throws Exception {
        String owners = queryOne(ADMIN, """
                SELECT string_agg(nspname || '=' || pg_get_userbyid(nspowner), ',' ORDER BY nspname)
                FROM pg_namespace WHERE nspname IN ('account', 'cis', 'payment_ops')""");
        assertThat(owners).isEqualTo("account=account_svc,cis=cis_svc,payment_ops=payment_svc");
    }
}
