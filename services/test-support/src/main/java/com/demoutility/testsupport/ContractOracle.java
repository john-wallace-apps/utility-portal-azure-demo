package com.demoutility.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * The ratified OpenAPI files as a response oracle: a test hands it a response body and the operation it
 * came from, and it fails if the body breaks the contract (a missing required field, a wrong enum, a
 * pattern). OpenAPI 3.0 schemas are a dialect of JSON Schema draft 4, so each one is rewritten inline
 * ($refs resolved across files, `nullable` turned into a null type) and validated with networknt.
 */
public final class ContractOracle {

    /** The repository's contracts/ directory (Maven runs tests with the module as working directory). */
    private static final Path CONTRACTS = Path.of("..").toAbsolutePath().normalize().resolveSibling("contracts");
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String file;
    private final Map<String, JsonNode> docs = new HashMap<>();

    private ContractOracle(String file) {
        this.file = file;
    }

    public static ContractOracle of(String file) {
        return new ContractOracle(file);
    }

    /** Asserts body (JSON text) conforms to the response schema of method path status in this file. */
    public void assertConforms(String method, String path, int status, String body) {
        JsonNode operation = doc(file).path("paths").path(path).path(method.toLowerCase());
        assertThat(operation.isMissingNode()).as("%s %s in %s", method, path, file).isFalse();
        JsonNode response = resolve(file, operation.path("responses").path(String.valueOf(status)));
        JsonNode content = response.path("content");
        JsonNode schema = content.path(content.fieldNames().next()).path("schema");
        JsonNode inline = inline(response.has("$origin") ? response.get("$origin").asText() : file, schema);
        Set<ValidationMessage> errors;
        try {
            SchemaValidatorsConfig config = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build();
            errors = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V4).getSchema(inline, config)
                    .validate(JSON.readTree(body));
        } catch (IOException e) {
            throw new AssertionError("Response is not JSON", e);
        }
        assertThat(errors).as("%s %s %d against %s", method, path, status, file).isEmpty();
    }

    /**
     * Whether body (JSON text) conforms to the named component schema of this file, e.g. a request body
     * (NIS-14: judging a hand-written validator by the yaml). Returns the messages; empty means valid.
     */
    public Set<ValidationMessage> errorsAgainstSchema(String schemaName, String body) {
        JsonNode schema = doc(file).path("components").path("schemas").path(schemaName);
        assertThat(schema.isMissingNode()).as("schema %s in %s", schemaName, file).isFalse();
        try {
            SchemaValidatorsConfig config = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build();
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V4).getSchema(inline(file, schema), config)
                    .validate(JSON.readTree(body));
        } catch (IOException e) {
            throw new AssertionError("Body is not JSON", e);
        }
    }

    /** A response object may itself be a $ref (components/responses); remember which file it came from. */
    private JsonNode resolve(String from, JsonNode node) {
        if (!node.has("$ref")) {
            return node;
        }
        String[] target = target(from, node.get("$ref").asText());
        ObjectNode found = ((ObjectNode) doc(target[0]).at(target[1])).deepCopy();
        found.put("$origin", target[0]);
        return found;
    }

    /** Copies schema with every $ref replaced by its target (no cycles in these contracts). */
    private JsonNode inline(String from, JsonNode schema) {
        if (schema.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            schema.forEach(item -> out.add(inline(from, item)));
            return out;
        }
        if (!schema.isObject()) {
            return schema;
        }
        if (schema.has("$ref")) {
            String[] target = target(from, schema.get("$ref").asText());
            return inline(target[0], doc(target[0]).at(target[1]));
        }
        ObjectNode out = JsonNodeFactory.instance.objectNode();
        for (Iterator<Map.Entry<String, JsonNode>> it = schema.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> e = it.next();
            boolean schemaMap = e.getKey().equals("properties");
            if (e.getKey().equals("example") || e.getKey().equals("examples") || e.getKey().equals("nullable")
                    || e.getKey().startsWith("x-")) {
                continue;
            }
            if (schemaMap) {
                ObjectNode props = JsonNodeFactory.instance.objectNode();
                e.getValue().fields().forEachRemaining(p -> props.set(p.getKey(), inline(from, p.getValue())));
                out.set("properties", props);
            } else {
                out.set(e.getKey(), inline(from, e.getValue()));
            }
        }
        if (schema.path("nullable").asBoolean(false)) {
            return nullable(out);
        }
        return out;
    }

    private static JsonNode nullable(ObjectNode schema) {
        if (schema.has("type")) {
            ArrayNode types = JsonNodeFactory.instance.arrayNode().add(schema.get("type").asText()).add("null");
            schema.set("type", types);
            if (schema.has("enum")) {
                ((ArrayNode) schema.get("enum")).addNull();
            }
            return schema;
        }
        ObjectNode anyOf = JsonNodeFactory.instance.objectNode();
        anyOf.putArray("anyOf").add(schema).addObject().put("type", "null");
        return anyOf;
    }

    /** "./other.yaml#/a/b" or "#/a/b" from file from → [file, JSON pointer]. */
    private static String[] target(String from, String ref) {
        int hash = ref.indexOf('#');
        String targetFile = hash == 0 ? from : Path.of(ref.substring(0, hash)).getFileName().toString();
        return new String[] {targetFile, ref.substring(hash + 1)};
    }

    private JsonNode doc(String name) {
        return docs.computeIfAbsent(name, n -> {
            try {
                return YAML.readTree(CONTRACTS.resolve(n).toFile());
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read contract " + n, e);
            }
        });
    }
}
