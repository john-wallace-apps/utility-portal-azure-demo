package com.demoutility.payments.run;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.demoutility.payments.outbox.OutboxRelay.Drained;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** The outbox relay against a real broker, the events against the contract schemas, and the log guard. */
class RelayAndLogsTest {

    Harness h;

    @BeforeEach
    void setUp() throws Exception {
        h = new Harness();
    }

    @AfterEach
    void tearDown() {
        h.cis.close();
    }

    static JsonSchema schema(String event) {
        String root = Harness.SAMPLES.getParent().getParent().resolve("contracts/events/").toUri().toString();
        JsonSchemaFactory f = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012,
                b -> b.schemaMappers(m -> m.mapPrefix("https://demoutility.example/events/", root)));
        return f.getSchema(SchemaLocation.of("https://demoutility.example/events/" + event + ".schema.json"),
                SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build());
    }

    @Test
    void theRelayPublishesEachEventOnceKeyedByAccountAndValidAgainstTheSchemas() throws Exception {
        h.service(3).process(Harness.sample("PAY-20261204.csv"));
        // The broker is shared by every test class: read only what THIS drain publishes.
        Map<org.apache.kafka.common.TopicPartition, Long> start;
        try (KafkaConsumer<String, String> c = consumer()) {
            var parts = c.partitionsFor("payments").stream()
                    .map(p -> new org.apache.kafka.common.TopicPartition("payments", p.partition())).toList();
            start = c.endOffsets(parts);
        }
        Drained d = h.relay.drain();
        assertThat(d.published()).isEqualTo(1842);
        assertThat(d.pending()).isZero();
        assertThat(h.relay.drain().published()).isZero(); // nothing published twice by the relay itself

        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> c = consumer()) {
            c.assign(start.keySet());
            start.forEach(c::seek);
            long until = System.currentTimeMillis() + 30_000;
            while (records.size() < 1842 && System.currentTimeMillis() < until) {
                c.poll(Duration.ofMillis(500)).forEach(records::add);
            }
        }
        assertThat(records).hasSize(1842);
        ObjectMapper json = new ObjectMapper();
        JsonSchema envelope = schema("envelope");
        JsonSchema posted = schema("payment.posted.v1");
        for (ConsumerRecord<String, String> r : records.subList(0, 50)) {
            JsonNode e = json.readTree(r.value());
            assertThat(r.key()).isEqualTo(e.get("accountid").asText());
            assertThat(envelope.validate(e)).as(r.value()).isEmpty();
            assertThat(posted.validate(e)).as(r.value()).isEmpty();
        }
        JsonNode demo = records.stream().map(r -> read(json, r.value()))
                .filter(e -> e.at("/data/paymentId").asText().equals("BANK-20261204-000117")).findFirst().orElseThrow();
        assertThat(demo.at("/data/accountId").asText()).isEqualTo("0000-1234-56");
        assertThat(demo.at("/data/amount").asText()).isEqualTo("128.47");
    }

    @Test
    void aBrokerOutageLeavesEventsPendingWithoutThrowing() throws Exception {
        h.service(3).process(Harness.sample("PAY-20261204.csv"));
        var deadRelay = new com.demoutility.payments.outbox.OutboxRelay(h.jdbc, h.tx,
                Harness.kafka("127.0.0.1:1"), Duration.ofSeconds(2));
        Drained d = deadRelay.drain();
        assertThat(d.published()).isZero();
        assertThat(d.pending()).isEqualTo(1842);
    }

    /** Class 1 and 4: no secret, token or raw row in the logs, across a run, a 401, retries and a 422. */
    @Test
    void logsNeverCarryTheSecretTheTokenOrARawRow() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
        try {
            h.cis.tokenStatus = 401;
            h.service(3).process(Harness.sample("PAY-20261204.csv"));
            h.cis.tokenStatus = 200;
            h.cis.failAfterRows = 0;
            h.cis.failBatches = 5;
            h.service(2).process(Harness.sample("PAY-20261204.csv"));
            h.cis.failBatches = 0;
            h.cis.refuseWith = 422;
            h.service(2).process(Harness.sample("PAY-20261204.csv"));
            h.service(3).process(Harness.sample("PAY-20261204.csv"));
        } finally {
            root.detachAppender(logs);
        }
        StringBuilder all = new StringBuilder();
        for (ILoggingEvent e : logs.list) {
            all.append(e.getFormattedMessage()).append('\n');
            if (e.getThrowableProxy() != null) {
                all.append(e.getThrowableProxy().getMessage()).append('\n');
            }
        }
        String text = all.toString();
        assertThat(text).contains("PAY-20261204.csv"); // the capture works
        assertThat(text).doesNotContain("local-only-secret-9c1e").doesNotContain(StubCis.TOKEN);
        List<String> lines = Files.readAllLines(Harness.SAMPLES.resolve("PAY-20261204.csv"));
        for (String raw : List.of(lines.get(118), lines.get(213), lines.get(878), lines.get(1504))) {
            assertThat(text).doesNotContain(raw);
        }
        assertThat(text).doesNotContain("0000-1234-56").doesNotContain("128.47");
    }

    private static KafkaConsumer<String, String> consumer() {
        return new KafkaConsumer<>(Map.of("bootstrap.servers", Harness.KAFKA.getBootstrapServers(),
                "group.id", "t-" + UUID.randomUUID(), "auto.offset.reset", "earliest"),
                new StringDeserializer(), new StringDeserializer());
    }

    private static JsonNode read(ObjectMapper json, String s) {
        try {
            return json.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
