package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Class 2 (AC #3, #6). Each guard has a test that passes EVERY other guard, so deleting that guard
 * alone turns the test red (NIS-16 counsel: a role check must not mask a lost audience check).
 */
class SecurityTest extends MockCisTest {

    private static final String SUMMARY = "/internal/accounts/0000-1234-56/summary";
    /** No such endpoint: a request that passes security here gets 404, one refused by it 401 or 403. */
    private static final String OPS_NOWHERE = "/api/ops/no-such-endpoint";

    private HttpStatus status(String path, String token) {
        return HttpStatus.valueOf(get(path, token).getStatusCode().value());
    }

    @Test
    void aServiceTokenReadsInternalEndpoints() {
        assertThat(status(SUMMARY, service())).isEqualTo(HttpStatus.OK);
    }

    @Test
    void noTokenIs401AsAProblem() {
        ResponseEntity<String> r = get(SUMMARY, null);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
    }

    @Test
    void anExpiredTokenIs401() {
        assertThat(status(SUMMARY, IDP.expiredToken(CIS, "cis.internal"))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** Issuer guard: right key, audience and role, wrong issuer. */
    @Test
    void anotherIssuersTokenIs401() {
        assertThat(status(SUMMARY, IDP.tokenFromIssuer("http://127.0.0.1:1/realms/other", CIS, "cis.internal")))
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aTokenSignedByAnUnknownKeyIs401() {
        assertThat(status(SUMMARY, IDP.tokenSignedByStranger(CIS, "cis.internal"))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** Decoder audience guard: an audience this service does not serve, with the internal role. */
    @Test
    void aTokenForAnotherServiceIs401() {
        assertThat(status(SUMMARY, IDP.token("account-internal", "cis.internal"))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** AC #3: a customer token on an internal endpoint. */
    @Test
    void aCustomerTokenIs403OnInternal() {
        ResponseEntity<String> r = get(SUMMARY, IDP.token(USER, "customer"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
    }

    @Test
    void anOpsTokenIs403OnInternal() {
        assertThat(status(SUMMARY, IDP.token(USER, "ops-admin"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /** /internal audience guard alone: a user-audience token that does carry cis.internal. */
    @Test
    void theInternalRoleUnderTheUserAudienceIs403() {
        assertThat(status(SUMMARY, IDP.token(USER, "cis.internal"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /** /internal role guard alone: the right audience without the role. */
    @Test
    void theInternalAudienceWithoutTheRoleIs403() {
        assertThat(status(SUMMARY, IDP.token(CIS))).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(status(SUMMARY, IDP.token(CIS, "customer", "ops-admin"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void anOpsTokenPassesTheApiGate() {
        assertThat(status(OPS_NOWHERE, IDP.token(USER, "ops-admin"))).isEqualTo(HttpStatus.NOT_FOUND);
    }

    /** AC #6 and the /api audience guard alone: an internal-audience token that carries ops-admin. */
    @Test
    void anInternalTokenIs403OnApi() {
        assertThat(status(OPS_NOWHERE, service())).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(status(OPS_NOWHERE, IDP.token(CIS, "ops-admin"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /** /api role guard alone: the user audience without ops-admin. */
    @Test
    void aCustomerTokenIs403OnApi() {
        assertThat(status(OPS_NOWHERE, IDP.token(USER, "customer"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void anyOtherPathIsRefused() {
        assertThat(status("/somewhere-else", service())).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
