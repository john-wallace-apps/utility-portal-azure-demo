package com.demoutility.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class ServiceSecurityTest {

    private static Jwt jwt(List<String> aud, Map<String, Object> extra) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "RS256").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).audience(aud);
        extra.forEach(b::claim);
        return b.build();
    }

    private static boolean granted(AudienceAndRole rule, Jwt jwt) {
        return rule.check(() -> new JwtAuthenticationToken(jwt), null).isGranted();
    }

    @Test
    void aBlankSettingStopsStartup() {
        assertThatThrownBy(() -> ServiceJwt.decoder("", "http://idp/jwks", Set.of("cis-internal")))
                .hasMessageContaining("JWT_ISSUER_URI");
        assertThatThrownBy(() -> ServiceJwt.decoder("http://idp", " ", Set.of("cis-internal")))
                .hasMessageContaining("JWT_JWK_SET_URI");
        assertThatThrownBy(() -> ServiceJwt.decoder("http://idp", "http://idp/jwks", Set.of()))
                .hasMessageContaining("audience");
        assertThatThrownBy(() -> new AudienceAndRole("cis-internal", "cis.internal", ""))
                .hasMessageContaining("JWT_ROLE_CLAIM");
    }

    @Test
    void bothAudienceAndRoleAreNeeded() {
        AudienceAndRole rule = new AudienceAndRole("cis-internal", "cis.internal", "realm_access.roles");
        Map<String, Object> role = Map.of("realm_access", Map.of("roles", List.of("cis.internal")));
        assertThat(granted(rule, jwt(List.of("cis-internal"), role))).isTrue();
        assertThat(granted(rule, jwt(List.of("account-api"), role))).isFalse();
        assertThat(granted(rule, jwt(List.of("cis-internal"), Map.of("realm_access", Map.of("roles", List.of("customer")))))).isFalse();
    }

    @Test
    void rolesComeFromTheOneConfiguredPathOnly() {
        AudienceAndRole rule = new AudienceAndRole("cis-internal", "cis.internal", "realm_access.roles");
        // The role in another claim (Entra's `roles`) grants nothing when the path is realm_access.roles.
        assertThat(granted(rule, jwt(List.of("cis-internal"), Map.of("roles", List.of("cis.internal"))))).isFalse();
        // A mistyped claim (a string, not a list) grants nothing.
        assertThat(granted(rule, jwt(List.of("cis-internal"), Map.of("realm_access", Map.of("roles", "cis.internal"))))).isFalse();
        AudienceAndRole entra = new AudienceAndRole("cis-internal", "cis.internal", "roles");
        assertThat(granted(entra, jwt(List.of("cis-internal"), Map.of("roles", List.of("cis.internal"))))).isTrue();
    }
}
