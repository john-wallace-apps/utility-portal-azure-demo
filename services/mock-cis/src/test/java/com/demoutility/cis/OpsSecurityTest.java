package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/**
 * AC #1 (class 2): every ops route the Mock CIS serves refuses all but an ops-admin token with the user
 * audience. Run over each REAL route, so a route added outside the /api gate would fail here. The guard is
 * proven by weakening it (the role half of AudienceAndRole), never by deleting the matcher: a deleted
 * matcher falls through to denyAll and still answers 403.
 */
class OpsSecurityTest extends MockCisTest {

    private record Route(HttpMethod method, String path, String body) {}

    private static final String RUN = "00000000-0000-4000-8000-000000009999";
    private static final List<Route> ROUTES = List.of(
            new Route(HttpMethod.GET, "/api/ops/work-queue", null),
            new Route(HttpMethod.POST, "/api/ops/work-queue/SR-00000002/confirm", null),
            new Route(HttpMethod.POST, "/api/ops/work-queue/SR-00000002/reject", "{\"reasonCode\":\"OTHER\",\"reasonText\":\"x\"}"),
            new Route(HttpMethod.GET, "/api/ops/settings", null),
            new Route(HttpMethod.PUT, "/api/ops/settings", "{\"autoConfirm\":false,\"autoConfirmDelaySeconds\":10}"),
            new Route(HttpMethod.GET, "/api/ops/payment-runs", null),
            new Route(HttpMethod.GET, "/api/ops/payment-runs/" + RUN + "/quarantine", null));

    private int status(Route r, String token) {
        return exchange(r.method(), r.path(), token, r.body()).getStatusCode().value();
    }

    @Test
    void noTokenIs401OnEveryRoute() {
        for (Route r : ROUTES) {
            assertThat(status(r, null)).as(r.toString()).isEqualTo(401);
        }
    }

    /** The case a no-token probe cannot see: a valid, signed customer token. */
    @Test
    void aCustomerTokenIs403OnEveryRoute() {
        String customer = IDP.token(USER, Map.of("account_id", "0000-1234-56"), "customer");
        for (Route r : ROUTES) {
            assertThat(status(r, customer)).as(r.toString()).isEqualTo(403);
        }
    }

    @Test
    void aServiceTokenIs403OnEveryRoute() {
        for (Route r : ROUTES) {
            assertThat(status(r, service())).as(r.toString()).isEqualTo(403);
            assertThat(status(r, IDP.token(CIS, "ops-admin"))).as("ops role, internal audience " + r).isEqualTo(403);
        }
    }

    @Test
    void theUserAudienceWithoutTheRoleIs403OnEveryRoute() {
        for (Route r : ROUTES) {
            assertThat(status(r, IDP.token(USER))).as(r.toString()).isEqualTo(403);
        }
    }

    @Test
    void anOpsAdminPassesTheGateOnEveryRoute() {
        String ops = IDP.token(USER, "ops-admin");
        for (Route r : ROUTES) {
            assertThat(status(r, ops)).as(r.toString()).isNotIn(401, 403);
        }
    }
}
