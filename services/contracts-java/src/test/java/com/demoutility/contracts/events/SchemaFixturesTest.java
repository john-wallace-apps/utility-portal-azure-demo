package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.ValidationMessage;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** AC #1: every valid fixture passes its schema; every invalid one (named for the rule it breaks) fails. */
class SchemaFixturesTest {

  @TestFactory
  Stream<DynamicTest> validFixturesPass() {
    return Contracts.EVENTS.stream().flatMap(e -> {
      assertThat(Contracts.fixtures(e, "valid-")).as("valid fixtures for " + e).isNotEmpty();
      return Contracts.fixtures(e, "valid-").stream().map(p -> DynamicTest.dynamicTest(e + "/" + p.getFileName(),
          () -> assertThat(validate(e, p)).as("errors").isEmpty()));
    });
  }

  @TestFactory
  Stream<DynamicTest> invalidFixturesFail() {
    return Contracts.EVENTS.stream().flatMap(e -> Contracts.fixtures(e, "invalid-").stream()
        .map(p -> DynamicTest.dynamicTest(e + "/" + p.getFileName(),
            () -> assertThat(validate(e, p)).as("errors").isNotEmpty())));
  }

  private static Set<ValidationMessage> validate(String event, Path fixture) {
    return Contracts.schema(event).validate(Contracts.json(fixture));
  }
}
