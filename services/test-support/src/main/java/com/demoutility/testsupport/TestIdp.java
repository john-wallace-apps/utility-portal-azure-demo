package com.demoutility.testsupport;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A local identity provider for tests: it signs real RS256 tokens and serves its public key over HTTP,
 * so the service under test points JWT_JWK_SET_URI here and runs its PRODUCTION decoder unchanged
 * (NIS-16 counsel: a swapped-in test decoder would let a lost issuer or audience check pass every test).
 * Keys are generated per run; no key material is in the repo.
 */
public final class TestIdp {

    public static final String ROLE_CLAIM = "realm_access.roles";

    private static TestIdp instance;

    private final RSAKey key;
    private final RSAKey stranger;
    private final HttpServer server;

    private TestIdp() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test-" + UUID.randomUUID()).generate();
        stranger = new RSAKeyGenerator(2048).keyID("stranger").generate();
        byte[] jwks = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwks.length);
            exchange.getResponseBody().write(jwks);
            exchange.close();
        });
        server.start();
    }

    public static synchronized TestIdp get() {
        if (instance == null) {
            try {
                instance = new TestIdp();
            } catch (Exception e) {
                throw new IllegalStateException("Could not start the test identity provider", e);
            }
        }
        return instance;
    }

    public String issuer() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/realms/test";
    }

    public String jwkSetUri() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
    }

    /** A valid token for the audience, with the roles under realm_access.roles. */
    public String token(String audience, String... roles) {
        return sign(key, claims(issuer(), audience, Instant.now().plusSeconds(300), roles));
    }

    /**
     * A valid token with extra claims (an account claim, a client id) beside the roles. An extra claim
     * named like a standard one replaces it.
     */
    public String token(String audience, Map<String, Object> extraClaims, String... roles) {
        JWTClaimsSet.Builder b = new JWTClaimsSet.Builder(claims(issuer(), audience, Instant.now().plusSeconds(300), roles));
        extraClaims.forEach(b::claim);
        return sign(key, b.build());
    }

    public String expiredToken(String audience, String... roles) {
        return sign(key, claims(issuer(), audience, Instant.now().minusSeconds(600), roles));
    }

    public String tokenFromIssuer(String issuer, String audience, String... roles) {
        return sign(key, claims(issuer, audience, Instant.now().plusSeconds(300), roles));
    }

    /** Signed by a key the JWKS does not publish. */
    public String tokenSignedByStranger(String audience, String... roles) {
        return sign(stranger, claims(issuer(), audience, Instant.now().plusSeconds(300), roles));
    }

    private static JWTClaimsSet claims(String issuer, String audience, Instant expires, String... roles) {
        return new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("test-" + UUID.randomUUID())
                .audience(audience)
                .issueTime(Date.from(expires.minusSeconds(300)))
                .expirationTime(Date.from(expires))
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
    }

    private static String sign(RSAKey with, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(with.getKeyID()).type(JOSEObjectType.JWT).build(), claims);
            jwt.sign(new RSASSASigner(with));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
