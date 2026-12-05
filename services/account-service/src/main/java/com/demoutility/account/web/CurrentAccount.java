package com.demoutility.account.web;

import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * The one place that decides whose account a request acts on (class 2): the validated token's account
 * claim (ACCOUNT_CLAIM, admin-set in the identity provider, never user-editable), and nothing from the
 * path, query or body. The value must look like an account id, so nothing a token carries can shape the
 * CIS URL. The CIS trusts our service token for EVERY account and APIM does no account scoping, so this
 * class is the only guard between a customer and another account's data (NIS-15 counsel).
 * NIS-26's Entra fallback (oid looked up server-side) plugs in here.
 */
@Component
public class CurrentAccount {

    private static final Pattern ACCOUNT_ID = Pattern.compile("^\\d{4}-\\d{4}-\\d{2}$");

    private final String claim;

    public CurrentAccount(@Value("${demo.account-claim}") String claim) {
        if (claim == null || claim.isBlank()) {
            throw new IllegalStateException("ACCOUNT_CLAIM is blank: refusing to start without it");
        }
        this.claim = claim.trim();
    }

    /** The token's account id, or empty when the claim is missing, not a string, or malformed. */
    public Optional<String> from(Jwt jwt) {
        return jwt.getClaims().get(claim) instanceof String id && ACCOUNT_ID.matcher(id).matches()
                ? Optional.of(id)
                : Optional.empty();
    }

    /** For controllers: SecurityConfig already refused a token without one, so empty here is a bug; fail closed. */
    public String of(Jwt jwt) {
        return from(jwt).orElseThrow(() -> new AccessDeniedException("No account in the token"));
    }
}
