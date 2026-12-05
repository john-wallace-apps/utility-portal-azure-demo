package com.demoutility.cis;

import com.demoutility.testsupport.ContractOracle;
import com.demoutility.testsupport.ServiceDatabase;
import com.demoutility.testsupport.TestIdp;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The real Mock CIS against a real Postgres prepared as Azure will be (its own Flyway runs at startup, as
 * cis_svc, with the seed on) and a local identity provider whose JWKS the PRODUCTION decoder reads.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
public abstract class MockCisTest {

    protected static final String CIS = "cis-internal";
    protected static final String USER = "account-api";
    protected static final TestIdp IDP = TestIdp.get();
    protected static final ContractOracle CONTRACT = ContractOracle.of("cis-internal.openapi.yaml");

    @Autowired
    protected TestRestTemplate http;

    @DynamicPropertySource
    static void wiring(DynamicPropertyRegistry r) {
        ServiceDatabase.ensurePrepared();
        r.add("spring.datasource.url", ServiceDatabase::jdbcUrl);
        r.add("spring.datasource.username", () -> "cis_svc");
        r.add("spring.datasource.password", () -> ServiceDatabase.password("cis_svc"));
        r.add("demo.seed", () -> "true");
        r.add("demo.jwt.issuer-uri", IDP::issuer);
        r.add("demo.jwt.jwk-set-uri", IDP::jwkSetUri);
        r.add("demo.jwt.role-claim", () -> TestIdp.ROLE_CLAIM);
    }

    /** A token any CIS caller holds: audience cis-internal, role cis.internal. */
    protected static String service() {
        return IDP.token(CIS, "cis.internal");
    }

    protected ResponseEntity<String> get(String path, String token) {
        return exchange(HttpMethod.GET, path, token, null);
    }

    protected ResponseEntity<String> post(String path, String token, String json) {
        return exchange(HttpMethod.POST, path, token, json);
    }

    protected ResponseEntity<String> exchange(HttpMethod method, String path, String token, String json) {
        HttpHeaders h = new HttpHeaders();
        if (token != null) {
            h.setBearerAuth(token);
        }
        h.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(path, method, new HttpEntity<>(json, h), String.class);
    }

    /** One value from the database, read as cis_svc. */
    protected static String sql(String query) throws SQLException {
        try (Connection c = ServiceDatabase.connect("cis_svc"); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery(query)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    protected static void exec(String ddl) throws SQLException {
        try (Connection c = ServiceDatabase.connect("cis_svc"); Statement st = c.createStatement()) {
            st.execute(ddl);
        }
    }
}
