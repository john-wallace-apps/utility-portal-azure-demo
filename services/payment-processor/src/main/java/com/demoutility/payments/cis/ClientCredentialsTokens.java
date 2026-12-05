package com.demoutility.payments.cis;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Interim client-credentials token fetch, cached until 30 s before it expires (so a long run renews
 * instead of failing with 401). Never logs the secret or the token. Replaced by ServiceTokens (NIS-15).
 */
public final class ClientCredentialsTokens implements TokenSupplier {

    private final RestClient http;
    private final String tokenUri;
    private final String clientId;
    private final String secret;
    private final String scope;
    private final Clock clock;
    private String token;
    private Instant renewAt = Instant.MIN;

    public ClientCredentialsTokens(RestClient http, String tokenUri, String clientId, String secret, String scope,
            Clock clock) {
        this.http = http;
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.secret = secret;
        this.scope = scope;
        this.clock = clock;
    }

    @Override
    public synchronized String token() {
        if (token == null || !clock.instant().isBefore(renewAt)) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", clientId);
            form.add("client_secret", secret);
            if (scope != null && !scope.isBlank()) {
                form.add("scope", scope);
            }
            JsonNode body = http.post().uri(tokenUri).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve()
                    .onStatus(s -> !s.is2xxSuccessful(), (req, res) -> {
                        throw new CisRefused("token endpoint answered " + res.getStatusCode().value());
                    })
                    .body(JsonNode.class);
            if (body == null || !body.hasNonNull("access_token")) {
                throw new CisRefused("token endpoint returned no access_token");
            }
            token = body.get("access_token").asText();
            long life = body.path("expires_in").asLong(60);
            renewAt = clock.instant().plusSeconds(Math.max(0, life - 30));
        }
        return token;
    }
}
