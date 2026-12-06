// NIS-62: creates the event topics from contracts/events/topics.json, the one home of their names
// (docs/contracts/events.md "Topics"). Run by compose's one-shot kafka-init on the Kafka image's own
// libraries (Jackson, kafka-clients); compiled by local/kafka/Dockerfile, which says why.
// Idempotent: a missing topic is created; one with fewer partitions is raised (auto-create made 1 before
// NIS-62); one with more fails, because Kafka cannot shrink a topic. Each .dlt topic gets its source's
// partitions and the dead-letter retention, set on every run. Exit 0 only when all are as stated.
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;

public class CreateTopics {
  public static void main(String[] args) throws Exception {
    JsonNode spec = new ObjectMapper().readTree(new File(args[0]));
    int partitions = spec.required("partitions").asInt();
    String dltSuffix = spec.required("deadLetterSuffix").asText();
    long dltRetentionMs = TimeUnit.DAYS.toMillis(spec.required("deadLetterRetentionDays").asLong());
    List<String> names = new ArrayList<>();
    for (JsonNode t : spec.required("topics")) names.add(t.required("name").asText());
    if (names.isEmpty()) throw new IllegalStateException("topics.json lists no topics");

    Map<String, Map<String, String>> wanted = new LinkedHashMap<>();   // topic -> its configs
    for (String n : names) {
      wanted.put(n, Map.of());
      wanted.put(n + dltSuffix, Map.of(TopicConfig.RETENTION_MS_CONFIG, Long.toString(dltRetentionMs)));
    }

    String bootstrap = System.getenv().getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "kafka:9092");
    try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap))) {
      Set<String> existing = admin.listTopics().names().get();
      List<NewTopic> create = new ArrayList<>();
      for (var e : wanted.entrySet())
        if (!existing.contains(e.getKey()))
          create.add(new NewTopic(e.getKey(), Optional.of(partitions), Optional.empty()).configs(e.getValue()));
      admin.createTopics(create).all().get();
      create.forEach(t -> System.out.println("kafka-init: created " + t.name() + " (" + partitions + " partitions)"));

      Map<String, NewPartitions> raise = new HashMap<>();
      for (var d : admin.describeTopics(wanted.keySet()).allTopicNames().get().values()) {
        int have = d.partitions().size();
        if (have > partitions)
          throw new IllegalStateException(d.name() + " has " + have + " partitions, topics.json says " + partitions
              + "; Kafka cannot shrink a topic: run tools/dev/lane-stack.sh down <stack> --wipe");
        if (have < partitions) {
          raise.put(d.name(), NewPartitions.increaseTo(partitions));
          System.out.println("kafka-init: raised " + d.name() + " from " + have + " to " + partitions + " partitions");
        } else if (create.stream().noneMatch(t -> t.name().equals(d.name()))) {
          System.out.println("kafka-init: exists " + d.name() + " (" + have + " partitions)");
        }
      }
      admin.createPartitions(raise).all().get();

      Map<ConfigResource, Collection<AlterConfigOp>> configs = new HashMap<>();
      wanted.forEach((topic, cfg) -> {
        if (!cfg.isEmpty()) configs.put(new ConfigResource(ConfigResource.Type.TOPIC, topic), cfg.entrySet().stream()
            .map(c -> new AlterConfigOp(new ConfigEntry(c.getKey(), c.getValue()), AlterConfigOp.OpType.SET)).toList());
      });
      admin.incrementalAlterConfigs(configs).all().get();
      System.out.println("kafka-init: " + wanted.size() + " topics as topics.json states");
    }
  }
}
