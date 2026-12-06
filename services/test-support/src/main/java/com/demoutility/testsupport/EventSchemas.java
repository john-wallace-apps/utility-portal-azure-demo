package com.demoutility.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import java.nio.file.Path;

/**
 * Checks an event against contracts/events (the strict schemas are a producer-side test guard, events.md
 * "Tolerant readers"). Run from a module directory, as ContractOracle is.
 */
public final class EventSchemas {

    private static final String BASE = "https://demoutility.example/events/";
    private static final String ROOT = Path.of("..").toAbsolutePath().normalize()
            .resolveSibling("contracts/events/").toUri().toString();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012,
            b -> b.schemaMappers(m -> m.mapPrefix(BASE, ROOT)));
    private static final ObjectMapper JSON = new ObjectMapper();

    /** {@code event} names the schema, e.g. "service-request.requested.v1". */
    public static void assertValid(String event, String json) {
        JsonSchema schema = FACTORY.getSchema(SchemaLocation.of(BASE + event + ".schema.json"),
                SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build());
        try {
            assertThat(schema.validate(JSON.readTree(json))).as(event).isEmpty();
        } catch (java.io.IOException e) {
            throw new AssertionError("not JSON", e);
        }
    }

    private EventSchemas() {}
}
