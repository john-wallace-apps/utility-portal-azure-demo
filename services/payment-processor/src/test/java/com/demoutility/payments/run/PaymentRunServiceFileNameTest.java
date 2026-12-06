package com.demoutility.payments.run;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The file-name rule has one home, docs/contracts/payment-file.md "The name rule" (NIS-43). The processor's
 * FILE_NAME and the payment.posted.v1 schema's fileName pattern are copies; this holds both to it, as
 * PaymentReasonContractTest does for the reason codes.
 */
class PaymentRunServiceFileNameTest {

    private static final Path REPO = Path.of("..").toAbsolutePath().normalize().getParent();

    @Test
    void theProcessorAndTheEventSchemaUseTheContractsNameRule() throws Exception {
        Matcher m = Pattern.compile("^- \\*\\*The name rule\\.\\*\\* The base name must match `([^`]+)`", Pattern.MULTILINE)
                .matcher(Files.readString(REPO.resolve("docs/contracts/payment-file.md")));
        assertThat(m.find()).as("payment-file.md states the name rule").isTrue();
        String contract = m.group(1);

        String schema = new ObjectMapper()
                .readTree(REPO.resolve("contracts/events/payment.posted.v1.schema.json").toFile())
                .findValue("fileName").get("pattern").asText();

        assertThat(PaymentRunService.FILE_NAME.pattern()).isEqualTo(contract);
        assertThat(schema).isEqualTo(contract);
    }
}
