package com.demoutility.security;

import java.time.Duration;
import java.util.Arrays;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

/**
 * The one way a service gets a token to call another service's /internal API (architecture.md §5): a
 * client-credentials grant against the configured token endpoint, the token cached and renewed for
 * the SERVICE. The outbound twin of {@link ServiceJwt}; every CIS caller (Account Service, Notification
 * Worker, Payment Processor) uses it, so the Azure switch (NIS-26) is made here once.
 *
 * <p>The principal is fixed: the default interceptor would key the cache by the user in the security
 * context, fetching one service token per customer (NIS-15 counsel). A 401 or 403 from the called
 * service drops the cached token, so the next call fetches a fresh one.
 */
public final class ServiceTokens {

    static final String REGISTRATION = "service";
    private static final Authentication SERVICE = new AnonymousAuthenticationToken(
            "service", "service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    private ServiceTokens() {}

    /**
     * @param scope blank for none (Keycloak maps the audience by client); Entra needs api://&lt;app&gt;/.default
     */
    public static ClientHttpRequestInterceptor clientCredentials(String tokenUri, String clientId, String clientSecret,
            String scope, Duration timeout) {
        ClientRegistration.Builder registration = ClientRegistration.withRegistrationId(REGISTRATION)
                .tokenUri(ServiceJwt.required("token URI", tokenUri))
                .clientId(ServiceJwt.required("client id", clientId))
                .clientSecret(ServiceJwt.required("client secret", clientSecret))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS);
        if (scope != null && !scope.isBlank()) {
            registration.scope(Arrays.stream(scope.trim().split("[\\s,]+")).toList());
        }
        InMemoryClientRegistrationRepository registrations = new InMemoryClientRegistrationRepository(registration.build());
        InMemoryOAuth2AuthorizedClientService cache = new InMemoryOAuth2AuthorizedClientService(registrations);

        AuthorizedClientServiceOAuth2AuthorizedClientManager manager =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, cache);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(c -> c.accessTokenResponseClient(tokenClient(timeout)))
                .build());

        OAuth2ClientHttpRequestInterceptor interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setClientRegistrationIdResolver(request -> REGISTRATION);
        interceptor.setPrincipalResolver(request -> SERVICE);
        interceptor.setAuthorizationFailureHandler(OAuth2ClientHttpRequestInterceptor.authorizationFailureHandler(cache));
        return interceptor;
    }

    /** The token request with the same timeouts as the call it serves (the default has none). */
    private static RestClientClientCredentialsTokenResponseClient tokenClient(Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        RestClientClientCredentialsTokenResponseClient client = new RestClientClientCredentialsTokenResponseClient();
        client.setRestClient(RestClient.builder()
                .requestFactory(factory)
                .messageConverters(c -> {
                    c.clear();
                    c.add(new FormHttpMessageConverter());
                    c.add(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        return client;
    }
}
