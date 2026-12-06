package com.demoutility.account.web;

import com.demoutility.security.AudienceAndRole;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/me (account-api Me): the signed-in user from the token's standard claims. Roles are read from
 * the ONE configured claim path (JWT_ROLE_CLAIM), by the same reader that grants them, and filtered to the
 * contract's two values: the portal shows the ops console from them (class 2, NIS-14 counsel). accountId
 * is null for a user with none (an ops clerk). Names and emails are returned, never logged.
 */
@RestController
public class MeController {

    private static final List<String> ROLES = List.of("customer", "ops-admin");

    private final CurrentAccount account;
    private final ObjectMapper json;
    private final String roleClaim;

    public MeController(CurrentAccount account, ObjectMapper json, @Value("${demo.jwt.role-claim}") String roleClaim) {
        this.account = account;
        this.json = json;
        this.roleClaim = roleClaim;
    }

    @GetMapping("/api/me")
    public ObjectNode me(@AuthenticationPrincipal Jwt jwt) {
        List<String> held = AudienceAndRole.roles(jwt, roleClaim);
        ObjectNode me = json.createObjectNode()
                .put("name", jwt.getClaimAsString("name"))
                .put("givenName", jwt.getClaimAsString("given_name"))
                .put("email", jwt.getClaimAsString("email"))
                .put("accountId", account.from(jwt).orElse(null));
        ArrayNode roles = me.putArray("roles");
        ROLES.stream().filter(held::contains).forEach(roles::add);
        return me;
    }
}
