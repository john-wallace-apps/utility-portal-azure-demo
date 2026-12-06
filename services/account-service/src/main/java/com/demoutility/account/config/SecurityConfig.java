package com.demoutility.account.config;

import com.demoutility.account.web.CurrentAccount;
import com.demoutility.security.AudienceAndRole;
import com.demoutility.security.ProblemResponses;
import com.demoutility.security.ServiceJwt;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Who may call what (architecture.md §5, account-api.md, never-exempt class 2):
 * <ul>
 *   <li>the decoder accepts this service's two audiences, account-api (users) and account-internal (the
 *       Mock CIS, NIS-14), so a token for another service is 401 and a service token here is a 403;</li>
 *   <li>/api/me (NIS-14): audience account-api AND role customer OR ops-admin, no account needed (an ops
 *       clerk calls it). The contract's "any user token" that still refuses a service token: a service
 *       token has neither role. Checked BEFORE /api/**, which would refuse an ops user;</li>
 *   <li>/api/**: audience account-api AND role customer AND an account claim ({@link CurrentAccount});
 *       an ops-admin, a service token, or a customer token without an account is 403;</li>
 *   <li>/internal/** (NIS-14, account-internal.openapi.yaml): audience account-internal AND role
 *       account.internal, held by the Mock CIS client alone; every other token is 403;</li>
 *   <li>actuator: open, but only health is exposed (application.yml);</li>
 *   <li>anything else: denied.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    @Value("${demo.jwt.user-audience}")
    private String userAudience;

    @Value("${demo.jwt.account-internal-audience}")
    private String accountInternalAudience;

    @Value("${demo.jwt.role-claim}")
    private String roleClaim;

    @Bean
    JwtDecoder jwtDecoder(@Value("${demo.jwt.issuer-uri}") String issuer, @Value("${demo.jwt.jwk-set-uri}") String jwks) {
        return ServiceJwt.decoder(issuer, jwks, List.of(userAudience, accountInternalAudience));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder, CurrentAccount account) throws Exception {
        AuthorizationManager<RequestAuthorizationContext> hasAccount = (auth, ctx) -> new AuthorizationDecision(
                auth.get() instanceof JwtAuthenticationToken t && account.from(t.getToken()).isPresent());
        AuthorizationManager<RequestAuthorizationContext> customer = AuthorizationManagers.allOf(
                new AudienceAndRole(userAudience, "customer", roleClaim), hasAccount);
        AuthorizationManager<RequestAuthorizationContext> anyUser = AuthorizationManagers.anyOf(
                new AudienceAndRole(userAudience, "customer", roleClaim),
                new AudienceAndRole(userAudience, "ops-admin", roleClaim));
        AuthorizationManager<RequestAuthorizationContext> mockCis =
                new AudienceAndRole(accountInternalAudience, "account.internal", roleClaim);
        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder)).authenticationEntryPoint(ProblemResponses.unauthorized()))
                .exceptionHandling(e -> e.authenticationEntryPoint(ProblemResponses.unauthorized())
                        .accessDeniedHandler(ProblemResponses.forbidden()))
                .authorizeHttpRequests(a -> a
                        // An error dispatch is internal (the request was already authorized to get here).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/**").permitAll()
                        .requestMatchers("/api/me").access(anyUser)
                        .requestMatchers("/api/**").access(customer)
                        .requestMatchers("/internal/**").access(mockCis)
                        .anyRequest().denyAll());
        return http.build();
    }
}
