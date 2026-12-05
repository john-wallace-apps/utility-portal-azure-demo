package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.ResponseEntity;

/**
 * Class 4: request content never reaches a log line or a problem `detail`/message (Jackson's messages
 * quote the input), and customer data the CIS returns is never logged.
 */
@ExtendWith(OutputCaptureExtension.class)
class LogSafetyTest extends MockCisTest {

    private static final String MARKER = "MARKER-7731-ELM";

    @Test
    void submittedValuesNeverReachLogsOrProblems(CapturedOutput output) {
        List<String> bodies = List.of(
                // invalid values
                "{\"address\":{\"line1\":\"" + MARKER + "\",\"city\":\"" + MARKER + "\",\"state\":\"" + MARKER
                        + "\",\"postalCode\":\"" + MARKER + "\"}}",
                // wrong types
                "{\"address\":{\"line1\":{\"x\":\"" + MARKER + "\"},\"city\":[\"" + MARKER + "\"],\"state\":\"OH\",\"postalCode\":\"43215\"}}",
                // malformed JSON
                "{\"address\":{\"line1\":\"" + MARKER + "\", \"city\" " + MARKER,
                "\"" + MARKER + "\"");
        for (String body : bodies) {
            ResponseEntity<String> r = post("/internal/addresses/check", service(), body);
            assertThat(r.getStatusCode().value()).as(body).isEqualTo(422);
            assertThat(r.getBody()).doesNotContain(MARKER);
        }
        ResponseEntity<String> batch = post("/internal/payments:batch", service(),
                "{\"runId\":\"" + MARKER + "\",\"fileName\":\"x\",\"payments\":[{\"paymentId\":\"" + MARKER
                        + "\",\"accountId\":\"" + MARKER + "\",\"amount\":\"" + MARKER + "\",\"currency\":\"USD\","
                        + "\"paidOn\":\"" + MARKER + "\",\"method\":\"ACH\"}]}");
        assertThat(batch.getStatusCode().value()).isEqualTo(422);
        assertThat(batch.getBody()).doesNotContain(MARKER);
        assertThat(output.getAll()).doesNotContain(MARKER);
    }

    @Test
    void contactAndAddressesAreNeverLogged(CapturedOutput output) {
        get("/internal/accounts/0000-1234-56/contact", service());
        get("/internal/accounts/0000-1234-56/service-addresses", service());
        get("/internal/accounts/0000-1234-56/summary", service());
        assertThat(output.getAll()).doesNotContain("j.rivera@example.com", "Jordan Rivera", "42 Elm Street");
    }
}
