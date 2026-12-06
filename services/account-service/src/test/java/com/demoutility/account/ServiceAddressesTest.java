package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.account.cis.ServiceAddresses;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * AC #4: an unknown service-address id and another account's give the identical result, and only the
 * caller's own list is ever asked for (no existence oracle). NIS-14's POST owns the HTTP-level 422.
 */
class ServiceAddressesTest extends AccountServiceTest {

    @Autowired
    private ServiceAddresses addresses;

    @Test
    void unknownAndForeignIdsAreIdenticallyEmpty() {
        stubRead(A, "service-addresses", addressesBody("SA-0001"));
        stubRead(B, "service-addresses", addressesBody("SA-0002"));

        assertThat(addresses.owned(A, "SA-0001")).isPresent();
        assertThat(addresses.owned(A, "SA-0001").get().path("id").asText()).isEqualTo("SA-0001");
        var foreign = addresses.owned(A, "SA-0002");
        var unknown = addresses.owned(A, "SA-9999");
        assertThat(foreign).isEmpty();
        assertThat(unknown).isEqualTo(foreign);
        assertThat(addresses.owned(A, null)).isEmpty();

        CIS.verify(0, getRequestedFor(urlPathEqualTo("/internal/accounts/" + B + "/service-addresses")));
        CIS.verify(0, getRequestedFor(urlPathMatching(".*SA-.*")));
    }
}
