package com.demoutility.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.UnsupportedCallbackException;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerToken;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerTokenCallback;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.core.publisher.Mono;

/** NIS-60: the Event Hubs sign-in handler, with a fake credential (never a real Azure call). */
class EntraOAuthBearerLoginCallbackHandlerTest {

    private static final String TOKEN = "eyJfake-not-a-real-token";
    private static final OffsetDateTime EXPIRES = OffsetDateTime.of(2026, 12, 7, 12, 0, 0, 0, ZoneOffset.UTC);

    private final List<String> requestedScopes = new ArrayList<>();
    private final AtomicInteger built = new AtomicInteger();

    private TokenCredential fake(AccessToken token) {
        return new TokenCredential() {
            @Override
            public Mono<AccessToken> getToken(TokenRequestContext request) {
                return Mono.fromCallable(() -> getTokenSync(request));
            }

            @Override
            public AccessToken getTokenSync(TokenRequestContext request) {
                requestedScopes.addAll(request.getScopes());
                return token;
            }
        };
    }

    private EntraOAuthBearerLoginCallbackHandler handler(TokenCredential credential, String clientId) {
        return new EntraOAuthBearerLoginCallbackHandler(() -> {
            built.incrementAndGet();
            return credential;
        }, name -> "AZURE_CLIENT_ID".equals(name) ? clientId : null);
    }

    private static Map<String, Object> configs(Object bootstrap, String protocol) {
        Map<String, Object> configs = new HashMap<>();
        configs.put("bootstrap.servers", bootstrap);
        configs.put("security.protocol", protocol);
        return configs;
    }

    private OAuthBearerToken signIn(EntraOAuthBearerLoginCallbackHandler handler, Object bootstrap) throws Exception {
        handler.configure(configs(bootstrap, "SASL_SSL"), "OAUTHBEARER", List.of());
        OAuthBearerTokenCallback callback = new OAuthBearerTokenCallback();
        handler.handle(new Callback[] {callback});
        return callback.token();
    }

    @Test
    void asksForTheNamespaceScopeAndMapsTheToken() throws Exception {
        OAuthBearerToken token = signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), "client-123"),
                List.of("evhns-demo.servicebus.windows.net:9093"));

        assertThat(requestedScopes).containsExactly("https://evhns-demo.servicebus.windows.net/.default");
        assertThat(token.value()).isEqualTo(TOKEN);
        assertThat(token.lifetimeMs()).isEqualTo(EXPIRES.toInstant().toEpochMilli());
        assertThat(token.scope()).containsExactly("https://evhns-demo.servicebus.windows.net/.default");
        assertThat(token.startTimeMs()).isNotNull();
    }

    @Test
    void scopeComesFromTheConfiguredHostNotAConstant() throws Exception {
        signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), null), "Other-NS.ServiceBus.Windows.Net:9093");

        assertThat(requestedScopes).containsExactly("https://other-ns.servicebus.windows.net/.default");
    }

    @Test
    void acceptsAStringBootstrapWithASchemePrefix() throws Exception {
        signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), null), "SASL_SSL://evhns-demo.servicebus.windows.net:9093");

        assertThat(requestedScopes).containsExactly("https://evhns-demo.servicebus.windows.net/.default");
    }

    @Test
    void principalIsTheClientIdOrAConstantNeverTheToken() throws Exception {
        OAuthBearerToken named = signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), "client-123"),
                "evhns-demo.servicebus.windows.net:9093");
        OAuthBearerToken unnamed = signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), " "),
                "evhns-demo.servicebus.windows.net:9093");

        assertThat(named.principalName()).isEqualTo("client-123");
        assertThat(unnamed.principalName()).isEqualTo(EntraOAuthBearerLoginCallbackHandler.DEFAULT_PRINCIPAL);
    }

    @Test
    void tokenToStringNeverCarriesTheValue() throws Exception {
        OAuthBearerToken token = signIn(handler(fake(new AccessToken(TOKEN, EXPIRES)), "client-123"),
                "evhns-demo.servicebus.windows.net:9093");

        assertThat(token.toString()).doesNotContain(TOKEN).doesNotContain("eyJ").contains("client-123");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "x.servicebus.windows.net.evil.example:9093",
        "evilservicebus.windows.net:9093",
        ".servicebus.windows.net:9093",
        "localhost:9092",
        "evhns-demo.servicebus.windows.net:9093,other.servicebus.windows.net:9093"
    })
    void refusesAnythingButOneEventHubsHost(String bootstrap) {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);

        assertThatThrownBy(() -> handler.configure(configs(bootstrap, "SASL_SSL"), "OAUTHBEARER", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bootstrap.servers");
        assertThat(built).hasValue(0);
    }

    @Test
    void refusesTwoHostsGivenAsAList() {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);

        assertThatThrownBy(() -> handler.configure(configs(List.of("a.servicebus.windows.net:9093",
                "b.servicebus.windows.net:9093"), "SASL_SSL"), "OAUTHBEARER", List.of()))
                .hasMessageContaining("exactly one");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SASL_PLAINTEXT", "PLAINTEXT", "SSL"})
    void refusesAnyProtocolButSaslSsl(String protocol) {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);

        assertThatThrownBy(() -> handler.configure(configs("evhns-demo.servicebus.windows.net:9093", protocol),
                "OAUTHBEARER", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("security.protocol must be SASL_SSL");
    }

    @Test
    void refusesAMissingProtocol() {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);

        assertThatThrownBy(() -> handler.configure(configs("evhns-demo.servicebus.windows.net:9093", null),
                "OAUTHBEARER", List.of()))
                .hasMessageContaining("security.protocol must be SASL_SSL");
    }

    @Test
    void refusesAnyMechanismButOauthBearer() {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);

        assertThatThrownBy(() -> handler.configure(configs("evhns-demo.servicebus.windows.net:9093", "SASL_SSL"),
                "PLAIN", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sasl.mechanism must be OAUTHBEARER");
    }

    @Test
    void refusesAnUnknownCallback() {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(new AccessToken(TOKEN, EXPIRES)), null);
        handler.configure(configs("evhns-demo.servicebus.windows.net:9093", "SASL_SSL"), "OAUTHBEARER", List.of());

        assertThatThrownBy(() -> handler.handle(new Callback[] {new NameCallback("user")}))
                .isInstanceOf(UnsupportedCallbackException.class);
    }

    @Test
    void aCredentialFailureIsAnIoErrorNamingTheScope() {
        TokenCredential failing = new TokenCredential() {
            @Override
            public Mono<AccessToken> getToken(TokenRequestContext request) {
                return Mono.error(new IllegalStateException("no identity"));
            }

            @Override
            public AccessToken getTokenSync(TokenRequestContext request) {
                throw new IllegalStateException("no identity");
            }
        };
        EntraOAuthBearerLoginCallbackHandler handler = handler(failing, null);
        handler.configure(configs("evhns-demo.servicebus.windows.net:9093", "SASL_SSL"), "OAUTHBEARER", List.of());

        assertThatThrownBy(() -> handler.handle(new Callback[] {new OAuthBearerTokenCallback()}))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("https://evhns-demo.servicebus.windows.net/.default")
                .hasMessageContaining("IllegalStateException");
    }

    @Test
    void anEmptyTokenIsAnIoError() {
        EntraOAuthBearerLoginCallbackHandler handler = handler(fake(null), null);
        handler.configure(configs("evhns-demo.servicebus.windows.net:9093", "SASL_SSL"), "OAUTHBEARER", List.of());

        assertThatThrownBy(() -> handler.handle(new Callback[] {new OAuthBearerTokenCallback()}))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("returned no token");
    }
}
