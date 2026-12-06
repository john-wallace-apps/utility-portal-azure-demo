package com.demoutility.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Grants a request only when its token carries BOTH the audience and the role (architecture.md §5):
 * a user token on /internal/** and a service token on /api/** are refused, as is a token with the right
 * audience but not the role. Roles are read from ONE claim path per environment (JWT_ROLE_CLAIM:
 * realm_access.roles in Keycloak, roles in Entra), never from several, so a user-editable claim in a
 * second place can never grant a role.
 */
public final class AudienceAndRole implements AuthorizationManager<RequestAuthorizationContext> {

    private final String audience;
    private final String role;
    private final String[] roleClaimPath;

    public AudienceAndRole(String audience, String role, String roleClaim) {
        this.audience = ServiceJwt.required("audience", audience);
        this.role = ServiceJwt.required("role", role);
        this.roleClaimPath = ServiceJwt.required("JWT_ROLE_CLAIM", roleClaim).split("\\.");
    }

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext ctx) {
        if (!(authentication.get() instanceof JwtAuthenticationToken token)) {
            return new AuthorizationDecision(false);
        }
        Jwt jwt = token.getToken();
        boolean audienceOk = jwt.getAudience() != null && jwt.getAudience().contains(audience);
        return new AuthorizationDecision(audienceOk && roles(jwt).contains(role));
    }

    /** The roles at the configured claim path, or none (a missing or mistyped claim grants nothing). */
    List<?> roles(Jwt jwt) {
        return rolesAt(jwt, roleClaimPath);
    }

    /**
     * The token's roles at the ONE configured claim path (JWT_ROLE_CLAIM), for code that shows roles
     * rather than checks them (the Account Service's /me, which the portal uses to show the ops console:
     * class 2). Same reader as the check, so what is shown and what is granted cannot differ.
     */
    public static List<String> roles(Jwt jwt, String roleClaim) {
        return rolesAt(jwt, ServiceJwt.required("JWT_ROLE_CLAIM", roleClaim).split("\\.")).stream()
                .filter(String.class::isInstance).map(String.class::cast).toList();
    }

    private static List<?> rolesAt(Jwt jwt, String[] path) {
        Object node = jwt.getClaims();
        for (String key : path) {
            node = node instanceof Map<?, ?> map ? map.get(key) : null;
        }
        return node instanceof Collection<?> c ? List.copyOf(c) : List.of();
    }
}
