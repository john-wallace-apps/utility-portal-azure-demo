package com.demoutility.payments.file;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** PaymentReason is a copy of payment-file.md's reason table (reason_text NOT NULL needs it): they match. */
class PaymentReasonContractTest {

    @Test
    void theCodesAndTextsAreTheContracts() throws Exception {
        Path doc = Path.of("..").toAbsolutePath().normalize().resolveSibling("docs/contracts/payment-file.md");
        Matcher m = Pattern.compile("^\\| QUARANTINED \\| `([A-Z_]+)` \\| (.+?) \\|$", Pattern.MULTILINE)
                .matcher(Files.readString(doc));
        Map<String, String> contract = new LinkedHashMap<>();
        while (m.find()) {
            contract.put(m.group(1), m.group(2));
        }
        Map<String, String> code = new LinkedHashMap<>();
        for (PaymentReason r : PaymentReason.values()) {
            code.put(r.name(), r.text());
        }
        assertThat(code).containsExactlyEntriesOf(contract);
    }
}
