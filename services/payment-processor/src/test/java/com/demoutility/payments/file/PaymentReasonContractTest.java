package com.demoutility.payments.file;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** PaymentReason's codes are payment-file.md's reason table's codes, in order. */
class PaymentReasonContractTest {

    @Test
    void theCodesAreTheContracts() throws Exception {
        Path doc = Path.of("..").toAbsolutePath().normalize().resolveSibling("docs/contracts/payment-file.md");
        Matcher m = Pattern.compile("^\\| QUARANTINED \\| `([A-Z_]+)` \\| (.+?) \\|$", Pattern.MULTILINE)
                .matcher(Files.readString(doc));
        List<String> contract = new ArrayList<>();
        while (m.find()) {
            contract.add(m.group(1));
        }
        assertThat(Arrays.stream(PaymentReason.values()).map(Enum::name)).containsExactlyElementsOf(contract);
    }
}
