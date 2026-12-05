package com.demoutility.testsupport;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The oracle is only worth having if it refuses: each broken body below must fail. */
class ContractOracleTest {

    private static final ContractOracle CIS = ContractOracle.of("cis-internal.openapi.yaml");

    @Test
    void aConformingBodyPasses() {
        assertThatCode(() -> CIS.assertConforms("POST", "/addresses/check", 200,
                "{\"serviceable\":true,\"services\":[\"GAS\"]}")).doesNotThrowAnyException();
        assertThatCode(() -> CIS.assertConforms("POST", "/payments:batch", 200,
                "{\"runId\":\"r\",\"results\":[{\"paymentId\":\"P\",\"outcome\":\"DUPLICATE\",\"postedAt\":null,"
                        + "\"original\":{\"runId\":null,\"postedOn\":\"2026-12-03\"}}]}")).doesNotThrowAnyException();
    }

    @Test
    void aMissingRequiredFieldFails() {
        assertThatThrownBy(() -> CIS.assertConforms("POST", "/addresses/check", 200, "{\"serviceable\":true}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aWrongEnumOrPatternThroughACrossFileRefFails() {
        assertThatThrownBy(() -> CIS.assertConforms("POST", "/payments:batch", 200,
                "{\"runId\":\"r\",\"results\":[{\"paymentId\":\"P\",\"outcome\":\"MAYBE\",\"postedAt\":null,\"original\":null}]}"))
                .isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> CIS.assertConforms("GET", "/accounts/{accountId}/payments", 200,
                "[{\"id\":\"P\",\"postedOn\":\"2026-12-02\",\"amount\":\"96.2\",\"method\":\"ACH\",\"fileName\":\"f\",\"status\":\"POSTED\"}]"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aNullWhereTheContractDisallowsItFails() {
        assertThatThrownBy(() -> CIS.assertConforms("GET", "/accounts/{accountId}/service-addresses", 200,
                "[{\"id\":\"SA-1\",\"address\":{\"line1\":\"x\",\"line2\":null,\"city\":\"c\",\"state\":\"OH\",\"postalCode\":\"43215\"},"
                        + "\"commodity\":\"GAS\",\"status\":\"ACTIVE\"}]"))
                .isInstanceOf(AssertionError.class);
    }
}
