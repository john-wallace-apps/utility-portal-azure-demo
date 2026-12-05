package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Never-exempt class 4 (customer data in events). Every property path in every event schema must be in
 * the checked-in allowlist (src/test/resources/allowed-event-properties.txt), so a new field fails until
 * someone adds it on purpose and a reviewer sees it. Every object schema is closed
 * (additionalProperties: false), so nothing rides in unnamed.
 */
class PrivacyAllowlistTest {

  @Test
  void everyEventPropertyIsAllowlisted() throws IOException {
    TreeSet<String> actual = new TreeSet<>();
    walk("envelope", Contracts.json("events/envelope.schema.json"), "", actual, new ArrayList<>());
    for (String e : Contracts.EVENTS) {
      walk(e, Contracts.json("events/" + e + ".schema.json"), "", actual, new ArrayList<>());
    }
    assertThat(actual).isEqualTo(allowlist());
  }

  @Test
  void everyObjectSchemaIsClosed() {
    List<String> open = new ArrayList<>();
    walk("envelope", Contracts.json("events/envelope.schema.json"), "", new TreeSet<>(), open);
    for (String e : Contracts.EVENTS) {
      walk(e, Contracts.json("events/" + e + ".schema.json"), "", new TreeSet<>(), open);
    }
    assertThat(open).as("object schemas without additionalProperties: false").isEmpty();
  }

  /** Collects "<schema>: a.b.c" for every declared property, and every open object schema. */
  private static void walk(String schema, JsonNode node, String path, TreeSet<String> props, List<String> open) {
    JsonNode properties = node.get("properties");
    if (properties != null) {
      boolean isEventRoot = path.isEmpty() && !schema.equals("envelope"); // closed by the envelope it composes
      JsonNode extra = node.get("additionalProperties");
      boolean closed = extra != null && extra.isBoolean() && !extra.asBoolean();
      if (!isEventRoot && !closed) open.add(schema + ": " + (path.isEmpty() ? "(root)" : path));
      properties.fields().forEachRemaining(f -> {
        String p = path.isEmpty() ? f.getKey() : path + "." + f.getKey();
        props.add(schema + ": " + p);
        walk(schema, f.getValue(), p, props, open);
      });
    }
  }

  private static TreeSet<String> allowlist() throws IOException {
    try (InputStream in = PrivacyAllowlistTest.class.getResourceAsStream("/allowed-event-properties.txt")) {
      TreeSet<String> out = new TreeSet<>();
      for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
        String l = line.strip();
        if (!l.isEmpty() && !l.startsWith("#")) out.add(l);
      }
      return out;
    }
  }
}
