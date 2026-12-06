package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.account.requests.NewRequestValidator;
import com.demoutility.contracts.BusinessZone;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The hand-written validator against the yaml (NIS-14 counsel R6): a body the contract's
 * NewServiceRequest rejects must be rejected here, and one it accepts must be accepted (dates are the
 * one rule the yaml cannot say: "after today" is checked here only). The messages are fixed customer
 * copy: no value, no regex, no zone name.
 */
class ValidatorContractTest {

    static final ObjectMapper JSON = new ObjectMapper();
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-05T17:00:00Z"), BusinessZone.ZONE);
    static final String D = "2026-12-19";
    static final String ADDR = "{\"line1\":\"118 Lakeview Drive\",\"city\":\"New Albany\",\"state\":\"OH\",\"postalCode\":\"43054\"}";
    static final String MOVE = "{\"type\":\"MOVE\",\"stop\":{\"serviceAddressId\":\"SA-0001\",\"date\":\"" + D
            + "\"},\"start\":{\"address\":" + ADDR + ",\"date\":\"" + D + "\"}}";
    static final String START = "{\"type\":\"START\",\"start\":{\"address\":" + ADDR + ",\"date\":\"" + D
            + "\"},\"meterAccess\":{\"phone\":\"(614) 555-0142\"}}";
    static final String STOP = "{\"type\":\"STOP\",\"stop\":{\"serviceAddressId\":\"SA-0001\",\"date\":\"" + D
            + "\"},\"finalBill\":{\"delivery\":\"EMAIL\"},\"finalReading\":\"REMOTE\"}";

    static Stream<Arguments> bodies() {
        return Stream.of(
                Arguments.of(MOVE, true),
                Arguments.of(START, true),
                Arguments.of(STOP, true),
                Arguments.of(MOVE.replace("}}", "},\"meterAccess\":{\"phone\":\"1\",\"notes\":\"gate\"},\"notifyEmail\":false}"), true),
                Arguments.of(STOP.replace("EMAIL\"}", "MAIL\",\"address\":" + ADDR + "}"), true),
                Arguments.of(ADDR.replace("43054", "43054-1234").transform(a -> MOVE.replace(ADDR, a)), true),
                Arguments.of("{\"type\":\"BOGUS\"}", false),
                Arguments.of(START.replace(",\"meterAccess\":{\"phone\":\"(614) 555-0142\"}", ""), false),
                Arguments.of(START.replace("(614) 555-0142", "x".repeat(31)), false),
                Arguments.of(MOVE.replace("\"state\":\"OH\"", "\"state\":\"oh\""), false),
                Arguments.of(MOVE.replace("43054", "4305"), false),
                Arguments.of(MOVE.replace("118 Lakeview Drive", ""), false),
                Arguments.of(MOVE.replace("118 Lakeview Drive", "x".repeat(101)), false),
                Arguments.of(MOVE.replace("New Albany", "x".repeat(61)), false),
                Arguments.of(STOP.replace("REMOTE", "SOMETIMES"), false),
                Arguments.of(STOP.replace(",\"finalBill\":{\"delivery\":\"EMAIL\"}", ""), false),
                Arguments.of(STOP.replace("\"EMAIL\"", "\"FAX\""), false),
                Arguments.of(MOVE.replace("\"date\":\"" + D + "\"}}", "\"date\":\"2026-13-01\"}}"), false),
                Arguments.of(MOVE.replace("}}", "},\"notifyEmail\":\"yes\"}"), false));
    }

    @ParameterizedTest
    @MethodSource("bodies")
    void theValidatorAgreesWithTheYaml(String body, boolean valid) throws Exception {
        // The yaml is the judge: the case's expectation must be what NewServiceRequest says.
        assertThat(AccountServiceTest.API.errorsAgainstSchema("NewServiceRequest", body).isEmpty()).as("yaml: " + body)
                .isEqualTo(valid);
        NewRequestValidator.Checked c = new NewRequestValidator(CLOCK).check(JSON.readTree(body));
        assertThat(c.ok()).as(body).isEqualTo(valid);
        if (!c.ok()) {
            c.errors().forEach(e -> assertThat(e.message()).doesNotContain("^").doesNotContain("America")
                    .doesNotContain("Lakeview").doesNotContain("4305").endsWith("."));
        }
    }
}
