package com.demoutility.cis.config;

import com.demoutility.security.AudienceAndRole;
import com.demoutility.security.ProblemResponses;
import com.demoutility.security.ServiceJwt;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Who may call what (architecture.md §5, never-exempt class 2):
 * <ul>
 *   <li>/internal/**: audience cis-internal AND role cis.internal (the service clients only);</li>
 *   <li>/api/**: audience account-api AND role ops-admin. The Mock CIS serves only /api/ops/** (the
 *       account-api contract), so every /api path here is an ops path and is refused by default;</li>
 *   <li>actuator: open, but only health is exposed (application.yml);</li>
 *   <li>anything else: denied.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    @Value("${demo.jwt.cis-internal-audience}")
    private String cisInternalAudience;

    @Value("${demo.jwt.user-audience}")
    private String userAudience;

    @Value("${demo.jwt.role-claim}")
    private String roleClaim;

    @Bean
    JwtDecoder jwtDecoder(@Value("${demo.jwt.issuer-uri}") String issuer, @Value("${demo.jwt.jwk-set-uri}") String jwks) {
        return ServiceJwt.decoder(issuer, jwks, List.of(cisInternalAudience, userAudience));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
        AudienceAndRole internal = new AudienceAndRole(cisInternalAudience, "cis.internal", roleClaim);
        AudienceAndRole ops = new AudienceAndRole(userAudience, "ops-admin", roleClaim);
        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder)).authenticationEntryPoint(ProblemResponses.unauthorized()))
                .exceptionHandling(e -> e.authenticationEntryPoint(ProblemResponses.unauthorized())
                        .accessDeniedHandler(ProblemResponses.forbidden()))
                .authorizeHttpRequests(a -> a
                        // An error dispatch is internal (the request was already authorized to get here).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/**").permitAll()
                        .requestMatchers("/internal/**").access(internal)
                        .requestMatchers("/api/**").access(ops)
                        .anyRequest().denyAll());
        return http.build();
    }
}
