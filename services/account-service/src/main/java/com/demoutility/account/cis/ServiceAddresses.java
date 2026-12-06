package com.demoutility.account.cis;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Whether a service address belongs to the account (NIS-15 AC #4; used by NIS-14's Stop and Move). Only
 * the account's OWN list is ever fetched and the id is looked up in it; cis-internal has no lookup by
 * address id, so an unknown id and another account's id are both empty and cannot be told apart (no
 * existence oracle, class 2).
 */
@Component
public class ServiceAddresses {

    private final CisClient cis;

    public ServiceAddresses(CisClient cis) {
        this.cis = cis;
    }

    public Optional<JsonNode> owned(String accountId, String serviceAddressId) {
        if (serviceAddressId == null) {
            return Optional.empty();
        }
        for (JsonNode address : cis.account(accountId, CisClient.Read.SERVICE_ADDRESSES)) {
            if (serviceAddressId.equals(address.path("id").asText(null))) {
                return Optional.of(address);
            }
        }
        return Optional.empty();
    }
}
