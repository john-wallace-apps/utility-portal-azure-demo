package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.demoutility.contracts.events.Topics;
import com.demoutility.testsupport.ContractOracle;
import com.demoutility.testsupport.ServiceDatabase;
import com.demoutility.testsupport.TestIdp;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.testcontainers.kafka.KafkaContainer;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
 * The real Account Service against a real Postgres prepared as Azure will be (its own Flyway runs as
 * account_svc), a local identity provider whose JWKS the PRODUCTION decoder reads, and WireMock in the
 * Mock CIS's place, token endpoint included. Every CIS stub body is checked against
 * cis-internal.openapi.yaml, so a stub cannot say what the contract forbids.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
public abstract class AccountServiceTest {

    protected static final String USER = "account-api";
    protected static final String A = "0000-1234-56";
    protected static final String B = "0000-7777-01";
    protected static final TestIdp IDP = TestIdp.get();
    protected static final ContractOracle API = ContractOracle.of("account-api.openapi.yaml");
    protected static final ContractOracle CIS_CONTRACT = ContractOracle.of("cis-internal.openapi.yaml");
    protected static final WireMockServer CIS = new WireMockServer(options().dynamicPort());
    /** Random per run, so no credential literal is in the repo. */
    protected static final String CLIENT_SECRET = UUID.randomUUID().toString();
    protected static final String SERVICE_TOKEN = "svc-" + UUID.randomUUID();

    /** A real broker; the six topics are created from contracts-java's Topics, as compose will (nothing auto-creates). */
    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        CIS.start();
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
        r.add("spring.datasource.username", () -> "account_svc");
        r.add("spring.datasource.password", () -> ServiceDatabase.password("account_svc"));
        r.add("demo.jwt.issuer-uri", IDP::issuer);
        r.add("demo.jwt.jwk-set-uri", IDP::jwkSetUri);
        r.add("demo.jwt.role-claim", () -> TestIdp.ROLE_CLAIM);
        r.add("demo.cis.base-url", CIS::baseUrl);
        r.add("demo.cis.token-uri", () -> CIS.baseUrl() + "/token");
        r.add("demo.cis.client-secret", () -> CLIENT_SECRET);
        r.add("demo.cis.timeout", () -> "1s");
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        // Tests drain the relay themselves, so each can stop it at the moment it needs.
        r.add("demo.outbox.poll-ms", () -> "3600000");
    }

    @BeforeEach
    void resetCis() {
        CIS.resetAll();
        CIS.stubFor(post(urlPathEqualTo("/token")).willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("{\"access_token\":\"" + SERVICE_TOKEN + "\",\"token_type\":\"Bearer\",\"expires_in\":300}")));
    }

    /** A signed-in customer of the account. */
    protected static String customer(String accountId) {
        return IDP.token(USER, Map.of("account_id", accountId), "customer");
    }

    /** Stubs GET /internal/accounts/{account}/{read} with a body the CIS contract allows. */
    protected static void stubRead(String accountId, String read, String body) {
        CIS_CONTRACT.assertConforms("GET", "/accounts/{accountId}/" + read, 200, body);
        CIS.stubFor(get(urlPathEqualTo("/internal/accounts/" + accountId + "/" + read))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(body)));
    }

    protected static String summaryBody(String accountId, String amountDue) {
        return """
                {"accountId":"%s","serviceAddress":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},
                 "service":{"status":"ACTIVE","commodity":"GAS"},"amountDue":"%s","dueDate":"2026-12-18",
                 "lastPayment":{"amount":"96.20","postedOn":"2026-12-02","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv"}}"""
                .formatted(accountId, amountDue);
    }

    protected static String addressesBody(String... ids) {
        StringBuilder b = new StringBuilder("[");
        for (String id : ids) {
            b.append(b.length() > 1 ? "," : "").append("""
                    {"id":"%s","address":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},
                     "commodity":"GAS","status":"ACTIVE"}""".formatted(id));
        }
        return b.append("]").toString();
    }

    protected ResponseEntity<String> apiGet(String path, String token) {
        return exchange(HttpMethod.GET, path, token, null);
    }

    protected ResponseEntity<String> apiPost(String path, String token, String json) {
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

    protected static void exec(String sql) throws SQLException {
        try (Connection c = ServiceDatabase.connect("account_svc"); Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }
}
