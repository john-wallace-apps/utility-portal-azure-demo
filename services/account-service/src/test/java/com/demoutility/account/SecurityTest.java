package com.demoutility.account;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Class 2. Each guard has a test whose token passes EVERY other guard, so deleting that guard alone
 * turns the test red (NIS-16 counsel; the deletion proofs are on the card).
 */
class SecurityTest extends AccountServiceTest {

    private static final String SUMMARY = "/api/account/summary";

    @BeforeEach
    void stubs() {
        stubRead(A, "summary", summaryBody(A, "128.47"));
    }

    private HttpStatus status(String token) {
        return HttpStatus.valueOf(apiGet(SUMMARY, token).getStatusCode().value());
    }

    @Test
    void aCustomerWithAnAccountReadsTheSummary() {
        assertThat(status(customer(A))).isEqualTo(HttpStatus.OK);
    }

    @Test
    void noTokenIs401AsAProblem() {
        ResponseEntity<String> r = apiGet(SUMMARY, null);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
    }

    @Test
    void anExpiredTokenIs401() {
        assertThat(status(IDP.expiredToken(USER, "customer"))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anotherIssuersTokenIs401() {
        assertThat(status(IDP.tokenFromIssuer("http://127.0.0.1:1/realms/other", USER, "customer")))
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aTokenSignedByAnUnknownKeyIs401() {
        assertThat(status(IDP.tokenSignedByStranger(USER, "customer"))).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** Decoder audience guard: a CIS service token (an audience this service does not serve). */
    @Test
    void aCisServiceTokenIs401() {
        assertThat(status(IDP.token("cis-internal", Map.of("account_id", A), "cis.internal", "customer")))
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** /api audience guard alone: this service's internal audience with the customer role and an account. */
    @Test
    void theInternalAudienceIs403OnApiEvenWithCustomerAndAnAccount() {
        ResponseEntity<String> r = apiGet(SUMMARY, IDP.token("account-internal", Map.of("account_id", A), "customer", "account.internal"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
    }

    /** Role guard alone: the user audience and an account, but ops-admin instead of customer. */
    @Test
    void anOpsAdminWithAnAccountIs403() {
        assertThat(status(IDP.token(USER, Map.of("account_id", A), "ops-admin"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    /** Account guard alone: the user audience and customer, no account claim. */
    @Test
    void aCustomerWithoutAnAccountIs403() {
        assertThat(status(IDP.token(USER, "customer"))).isEqualTo(HttpStatus.FORBIDDEN);
        CIS.verify(0, anyRequestedFor(anyUrl()));
    }

    /**
     * The chain's account guard alone, on a path with no endpoint: refused it is 403, passed it would be
     * 404. (On a real endpoint CurrentAccount.of fails closed too, which would mask the chain's guard.)
     */
    @Test
    void theChainRefusesACustomerWithoutAnAccountBeforeAnyEndpoint() {
        assertThat(apiGet("/api/no-such-endpoint", IDP.token(USER, "customer")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(apiGet("/api/no-such-endpoint", customer(A)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    /** A malformed claim never reaches the CIS, not even its token endpoint. */
    @Test
    void aMalformedAccountClaimIs403WithNoCisCall() {
        for (Object bad : new Object[] {"../0000-1234-56", "0000-1234-56/statements", "0000-1234-5", 123456, "", " 0000-1234-56"}) {
            assertThat(status(IDP.token(USER, Map.of("account_id", bad), "customer"))).as("%s", bad).isEqualTo(HttpStatus.FORBIDDEN);
        }
        CIS.verify(0, anyRequestedFor(anyUrl()));
    }

    /** The claim is read from ACCOUNT_CLAIM only: an account under another claim name grants nothing. */
    @Test
    void anAccountUnderAnotherClaimIs403() {
        assertThat(status(IDP.token(USER, Map.of("accountId", A, "sub", A), "customer"))).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void everyCustomerOperationRequiresTheAccount() {
        String noAccount = IDP.token(USER, "customer");
        for (String path : new String[] {"/api/account/statements", "/api/account/payments", "/api/account/service-addresses"}) {
            assertThat(apiGet(path, noAccount).getStatusCode()).as(path).isEqualTo(HttpStatus.FORBIDDEN);
        }
        assertThat(apiPost("/api/addresses/check", noAccount, "{}").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void pathsOutsideApiAreDenied() {
        assertThat(apiGet("/internal/service-requests/SR-10482", customer(A)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
