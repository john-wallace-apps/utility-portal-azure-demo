package com.demoutility.cis;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.demoutility.contracts.events.Topics;
import com.demoutility.testsupport.ContractOracle;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.kafka.KafkaContainer;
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
 * cis_svc, with the seed on), a local identity provider whose JWKS the PRODUCTION decoder reads, a real
 * Kafka broker with the six topics (NIS-17), and WireMock in the Account Service's place for the /internal
 * lookup, its token endpoint included.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
public abstract class MockCisTest {

    protected static final String CIS = "cis-internal";
    protected static final String USER = "account-api";
    protected static final TestIdp IDP = TestIdp.get();
    protected static final ContractOracle CONTRACT = ContractOracle.of("cis-internal.openapi.yaml");
    /** The Account Service's /internal lookup and the identity provider's token endpoint. */
    protected static final WireMockServer ACCOUNT = new WireMockServer(options().dynamicPort());
    /** Random per run, so no credential literal is in the repo. */
    protected static final String CLIENT_SECRET = UUID.randomUUID().toString();
    protected static final String LOOKUP_TOKEN = "svc-" + UUID.randomUUID();
    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        ACCOUNT.start();
        KAFKA.start();
        Properties p = new Properties();
        p.put("bootstrap.servers", KAFKA.getBootstrapServers());
        try (AdminClient admin = AdminClient.create(p)) {
            List<NewTopic> topics = new ArrayList<>();
            for (String t : Topics.ALL) {
                topics.add(new NewTopic(t, Topics.PARTITIONS, (short) 1));
                topics.add(new NewTopic(Topics.deadLetter(t), Topics.PARTITIONS, (short) 1));
            }
            admin.createTopics(topics).all().get();
        } catch (Exception e) {
            throw new IllegalStateException("could not create the topics", e);
        }
    }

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
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        r.add("demo.account-internal.base-url", ACCOUNT::baseUrl);
        r.add("demo.account-internal.token-uri", () -> ACCOUNT.baseUrl() + "/token");
        r.add("demo.account-internal.client-id", () -> "mock-cis");
        r.add("demo.account-internal.client-secret", () -> CLIENT_SECRET);
        r.add("demo.account-internal.timeout", () -> "1s");
        // Tests drive the relay and auto-confirm themselves, at the moment each needs.
        r.add("demo.outbox.poll-ms", () -> "3600000");
        r.add("demo.auto-confirm.poll-ms", () -> "3600000");
        r.add("demo.lookup-retry-ms", () -> "200,400,800");
    }

    @BeforeEach
    void resetAccountService() {
        ACCOUNT.resetAll();
        ACCOUNT.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/token")).willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("{\"access_token\":\"" + LOOKUP_TOKEN + "\",\"token_type\":\"Bearer\",\"expires_in\":300}")));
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
