package com.demoutility.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Class 2 on the two routes NIS-14 adds to SecurityConfig. /internal/** (AC #6): only audience
 * account-internal with role account.internal (the Mock CIS). /api/me: a user token (account-api) with
 * customer or ops-admin, no account needed; its roles come from the ONE configured claim path (the portal
 * shows the ops console from them). Each refusal test passes every guard but one, so deleting that guard
 * alone turns it red; the deletion proofs are on the card.
 */
class InternalAndMeTest extends AccountServiceTest {

    static final String REQUEST = "SR-30001";
    static final String INTERNAL = "/internal/service-requests/" + REQUEST;
    /** No endpoint here: refused is 403, admitted is 404, so the CHAIN's guard is proven alone. */
    static final String INTERNAL_NOWHERE = "/internal/nothing-here";
    static final String ME_NOWHERE_UNDER_API = "/api/me";
    static final com.demoutility.testsupport.ContractOracle INTERNAL_CONTRACT =
            com.demoutility.testsupport.ContractOracle.of("account-internal.openapi.yaml");

    @BeforeEach
    void seed() throws Exception {
        exec("TRUNCATE account.outbox, account.activity, account.service_request_step, account.service_request CASCADE");
        exec("""
                INSERT INTO account.service_request (id, account_id, type, status, payload, correlation_id, idempotency_key)
                VALUES ('%s', '%s', 'MOVE', 'SENT_TO_BILLING', '%s', '%s', 'k-internal')"""
                .formatted(REQUEST, A, ConsumersTest.DETAILS, "0".repeat(32)));
    }

    static String mockCis() {
        return IDP.token("account-internal", "account.internal");
    }

    int status(String path, String token) {
        return apiGet(path, token).getStatusCode().value();
    }

    /** AC #6: the Mock CIS reads the details, stop address resolved, as the contract shapes them. */
    @Test
    void theMockCisReadsTheDetails() throws Exception {
        ResponseEntity<String> r = apiGet(INTERNAL, mockCis());
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        INTERNAL_CONTRACT.assertConforms("GET", "/service-requests/{requestId}", 200, r.getBody());
        JsonNode body = ServiceRequestsTest.JSON.readTree(r.getBody());
        assertThat(body.get("accountId").asText()).isEqualTo(A);
        assertThat(body.at("/details/stop/address/line1").asText()).isEqualTo("42 Elm Street");
    }

    @Test
    void anUnknownRequestIs404() {
        assertThat(status("/internal/service-requests/SR-99999", mockCis())).isEqualTo(404);
    }

    /** AC #6: a customer token (audience account-api) is 403 on /internal. */
    @Test
    void aCustomerIs403OnInternal() {
        assertThat(status(INTERNAL, customer(A))).isEqualTo(403);
    }

    /** AC #6: ops-admin is 403 on /internal. */
    @Test
    void anOpsAdminIs403OnInternal() {
        assertThat(status(INTERNAL, IDP.token(USER, "ops-admin"))).isEqualTo(403);
    }

    /**
     * AC #6, "a cis.internal token": the role guard alone. Audience account-internal (passes the decoder and
     * the audience check), role cis.internal instead of account.internal: 403. On a path with no endpoint,
     * so deleting the role check gives 404, not 403.
     */
    @Test
    void theInternalAudienceWithoutTheRoleIs403() {
        assertThat(status(INTERNAL_NOWHERE, IDP.token("account-internal", "cis.internal"))).isEqualTo(403);
        assertThat(status(INTERNAL_NOWHERE, mockCis())).isEqualTo(404);
    }

    /** The audience guard alone: the role account.internal under the USER audience is 403. */
    @Test
    void theRoleWithoutTheInternalAudienceIs403() {
        assertThat(status(INTERNAL_NOWHERE, IDP.token(USER, "account.internal"))).isEqualTo(403);
    }

    /** A token for the CIS's own audience never reaches this service's rules: 401 at the decoder (NIS-41 note). */
    @Test
    void aCisAudienceTokenIs401() {
        assertThat(status(INTERNAL, IDP.token("cis-internal", "cis.internal"))).isEqualTo(401);
    }

    @Test
    void aCustomerReadsMe() throws Exception {
        ResponseEntity<String> r = apiGet("/api/me", IDP.token(USER,
                Map.of("account_id", A, "name", "Jordan Rivera", "given_name", "Jordan", "email", "j.rivera@example.com"),
                "customer", "default-roles-demo-utility", "offline_access", "uma_authorization"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        API.assertConforms("GET", "/me", 200, r.getBody());
        JsonNode me = ServiceRequestsTest.JSON.readTree(r.getBody());
        assertThat(me.get("accountId").asText()).isEqualTo(A);
        assertThat(me.get("roles")).hasSize(1);
        assertThat(me.at("/roles/0").asText()).isEqualTo("customer");
    }

    /** An ops clerk has no account: /me answers with accountId null (the /api/** rule would refuse). */
    @Test
    void anOpsAdminWithoutAnAccountReadsMe() throws Exception {
        ResponseEntity<String> r = apiGet("/api/me", IDP.token(USER,
                Map.of("name", "Avery Patel", "given_name", "Avery", "email", "a.patel@example.com"), "ops-admin"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        API.assertConforms("GET", "/me", 200, r.getBody());
        JsonNode me = ServiceRequestsTest.JSON.readTree(r.getBody());
        assertThat(me.get("accountId").isNull()).isTrue();
        assertThat(me.at("/roles/0").asText()).isEqualTo("ops-admin");
    }

    /**
     * Class 2 (NIS-14 counsel, John: fix here): a role in a SECOND claim path is no role. The token says
     * ops-admin in a top-level "roles" claim (not JWT_ROLE_CLAIM); /me must not show it, or the portal
     * would show the ops console to a customer.
     */
    @Test
    void aRoleOutsideTheConfiguredClaimPathIsNotShown() throws Exception {
        ResponseEntity<String> r = apiGet("/api/me", IDP.token(USER,
                Map.of("account_id", A, "roles", List.of("ops-admin"), "name", "J", "given_name", "J", "email", "j@example.com"),
                "customer"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ServiceRequestsTest.JSON.readTree(r.getBody()).get("roles").toString()).isEqualTo("[\"customer\"]");
    }

    /** The /me audience guard alone: the Mock CIS's audience (accepted by the decoder) with ops-admin is 403. */
    @Test
    void theInternalAudienceIs403OnMe() {
        assertThat(status(ME_NOWHERE_UNDER_API, IDP.token("account-internal", "ops-admin", "account.internal"))).isEqualTo(403);
    }

    /** The /me role guard alone: a user token with neither customer nor ops-admin is 403. */
    @Test
    void aUserWithNeitherRoleIs403OnMe() {
        assertThat(status(ME_NOWHERE_UNDER_API, IDP.token(USER, Map.of("account_id", A), "offline_access"))).isEqualTo(403);
    }
}
