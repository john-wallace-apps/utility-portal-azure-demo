package com.demoutility.payments.run;

import com.demoutility.payments.cis.CisPaymentsClient;
import com.demoutility.payments.cis.ClientCredentialsTokens;
import com.demoutility.payments.outbox.OutboxRelay;
import com.demoutility.payments.source.PaymentFile;
import com.demoutility.testsupport.ServiceDatabase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;

/**
 * The real schema (payment_ops V1 + seed, as payment_svc, via test-support's ServiceDatabase), a real Kafka
 * broker, and a {@link StubCis}. Each test gets fresh tables and a fresh stub.
 */
final class Harness {

    static final Path SAMPLES = Path.of("..").toAbsolutePath().normalize().resolveSibling("local/sample-files");
    static final Instant DEC_4_NOON_NY = Instant.parse("2026-12-04T17:00:00Z");
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");
    private static boolean started;

    final JdbcTemplate jdbc;
    final TransactionTemplate tx;
    final StubCis cis;
    final OutboxRelay relay;
    Clock clock = Clock.fixed(DEC_4_NOON_NY, ZoneOffset.UTC);

    static synchronized void start() throws Exception {
        if (started) {
            return;
        }
        ServiceDatabase.ensurePrepared();
        Flyway.configure().dataSource(ServiceDatabase.jdbcUrl(), "payment_svc", ServiceDatabase.password("payment_svc"))
                .schemas("payment_ops").defaultSchema("payment_ops").createSchemas(false)
                .locations("classpath:db/migration").load().migrate();
        KAFKA.start();
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(java.util.List.of(new NewTopic("payments", 3, (short) 1))).all().get();
        }
        started = true;
    }

    Harness() throws Exception {
        start();
        DriverManagerDataSource ds = new DriverManagerDataSource(ServiceDatabase.jdbcUrl(), "payment_svc",
                ServiceDatabase.password("payment_svc"));
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        jdbc.execute("TRUNCATE quarantined_row, outbox, payment_run CASCADE");
        cis = new StubCis();
        relay = new OutboxRelay(jdbc, tx, kafka(KAFKA.getBootstrapServers()), Duration.ofSeconds(10));
    }

    static KafkaTemplate<String, String> kafka(String bootstrap) {
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, 3000,
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 4000,
                ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 3000)));
    }

    PaymentRunService service(int attempts) {
        return service(attempts, 500);
    }

    PaymentRunService service(int attempts, int chunk) {
        RestClient http = RestClient.builder().build();
        ClientCredentialsTokens tokens = new ClientCredentialsTokens(http, cis.baseUrl() + "/token", "payment-processor",
                "local-only-secret-9c1e", "", clock);
        CisPaymentsClient client = new CisPaymentsClient(RestClient.builder().baseUrl(cis.baseUrl()).build(), tokens,
                attempts, Duration.ofMillis(10));
        return new PaymentRunService(jdbc, tx, client, clock, chunk);
    }

    static PaymentFile sample(String name) throws Exception {
        return new PaymentFile(name, Instant.parse("2026-12-04T07:06:00Z"), Files.readAllBytes(SAMPLES.resolve(name)));
    }

    static PaymentFile file(String name, String text) {
        return new PaymentFile(name, Instant.parse("2026-12-04T07:06:00Z"), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    Map<String, Object> run(String fileName) {
        return jdbc.queryForMap("SELECT * FROM payment_run WHERE file_name = ?", fileName);
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
