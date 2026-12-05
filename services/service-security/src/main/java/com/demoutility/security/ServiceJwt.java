package com.demoutility.security;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * The one way a service builds its JWT decoder (architecture.md §5): signature from the JWKS, expiry,
 * the configured issuer, and an audience the service serves. Every setting comes from env and none
 * may be blank: a decoder without an issuer or audience check would accept any signed token from the
 * same key set, so a blank setting stops the service at startup instead (fail closed).
 */
public final class ServiceJwt {

    private ServiceJwt() {}

    public static JwtDecoder decoder(String issuerUri, String jwkSetUri, Collection<String> audiences) {
        String issuer = required("JWT_ISSUER_URI", issuerUri);
        String jwks = required("JWT_JWK_SET_URI", jwkSetUri);
        if (audiences == null || audiences.isEmpty()) {
            throw new IllegalStateException("No audience configured: refusing to start without an audience check");
        }
        Set<String> accepted = Set.copyOf(audiences.stream().map(a -> required("audience", a)).toList());
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(
                JwtValidators.createDefaultWithIssuer(issuer), audienceIn(accepted))));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> audienceIn(Set<String> accepted) {
        OAuth2Error wrongAudience = new OAuth2Error("invalid_token", "The token is not for this service", null);
        return jwt -> jwt.getAudience() != null && jwt.getAudience().stream().anyMatch(accepted::contains)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(wrongAudience);
    }

    static String required(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set: refusing to start without it");
        }
        return value.trim();
    }
}
