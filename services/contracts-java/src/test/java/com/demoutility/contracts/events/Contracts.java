package com.demoutility.contracts.events;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Test helpers: the repo's contracts/ copied onto the test classpath (see the pom). */
final class Contracts {
  static final List<String> EVENTS = List.of(
      "service-request.requested.v1", "service-request.confirmed.v1",
      "service-request.rejected.v1", "payment.posted.v1");

  /** Strict reader: an unknown property fails (the producer-side guard; consumers are tolerant). */
  static final ObjectMapper STRICT = new ObjectMapper()
      .registerModule(new JavaTimeModule())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
      .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);

  private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(
      SpecVersion.VersionFlag.V202012,
      b -> b.schemaMappers(m -> m.mapPrefix("https://demoutility.example/events/", "classpath:contracts/events/")));
  private static final SchemaValidatorsConfig CONFIG =
      SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build();

  static JsonSchema schema(String event) {
    return FACTORY.getSchema(
        SchemaLocation.of("https://demoutility.example/events/" + event + ".schema.json"), CONFIG);
  }

  static Path dir(String relative) {
    URL url = Contracts.class.getClassLoader().getResource("contracts/" + relative);
    if (url == null) throw new IllegalStateException("contracts/" + relative + " is not on the test classpath");
    try {
      return Path.of(url.toURI());
    } catch (URISyntaxException e) {
      throw new IllegalStateException(e);
    }
  }

  static List<Path> fixtures(String event, String prefix) {
    try (Stream<Path> s = Files.list(dir("events/fixtures/" + event))) {
      return s.filter(p -> p.getFileName().toString().startsWith(prefix)).sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonNode json(Path p) {
    try {
      return STRICT.readTree(p.toFile());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonNode json(String relative) {
    return json(dir(relative));
  }

  static JsonNode openApi() {
    try (InputStream in = Files.newInputStream(dir("account-api.openapi.yaml"))) {
      return new ObjectMapper(new YAMLFactory()).readTree(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Contracts() {}
}
