package com.demoutility.messaging;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import com.azure.identity.DefaultAzureCredentialBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.AppConfigurationEntry;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.common.security.auth.AuthenticateCallbackHandler;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerTokenCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Kafka SASL OAUTHBEARER sign-in to Azure Event Hubs with an Entra token from the workload's managed
 * identity (ADR-009, NIS-60). It is switched on in Azure by env only, so the local stack (plain Kafka)
 * never loads it:
 * <pre>
 * SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL
 * SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER
 * SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG=org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;
 * SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler
 * </pre>
 * plus {@code KAFKA_BOOTSTRAP_SERVERS=<namespace>.servicebus.windows.net:9093} and {@code AZURE_CLIENT_ID}
 * (the user-assigned identity, which DefaultAzureCredential picks up). Spring Boot passes
 * {@code spring.kafka.properties.*} to the producer, the consumer and the admin client alike, so every
 * Kafka client of the app, the dead-letter recoverer's KafkaTemplate included, signs in the same way.
 * <p>
 * Rights are not decided here: each identity holds Data Sender or Receiver on single hubs (NIS-25's
 * Bicep). The checks below keep the bearer token on TLS and on an Event Hubs host; they fail at client
 * start with a message naming the setting. No token value is ever logged or put in a message.
 */
public class EntraOAuthBearerLoginCallbackHandler implements AuthenticateCallbackHandler {

    private static final Logger log = LoggerFactory.getLogger(EntraOAuthBearerLoginCallbackHandler.class);

    static final String EVENT_HUBS_DOMAIN = ".servicebus.windows.net";
    /** The principal Kafka logs on each refresh when AZURE_CLIENT_ID is unset. Never decoded from the token. */
    static final String DEFAULT_PRINCIPAL = "managed-identity";

    private final Supplier<TokenCredential> credentialFactory;
    private final Function<String, String> env;
    private TokenCredential credential;
    private String scope;
    private String principal;

    /** Kafka instantiates the handler by class name. */
    public EntraOAuthBearerLoginCallbackHandler() {
        this(() -> new DefaultAzureCredentialBuilder().build(), System::getenv);
    }

    EntraOAuthBearerLoginCallbackHandler(Supplier<TokenCredential> credentialFactory, Function<String, String> env) {
        this.credentialFactory = credentialFactory;
        this.env = env;
    }

    @Override
    public void configure(Map<String, ?> configs, String saslMechanism, List<AppConfigurationEntry> jaasConfigEntries) {
        if (!OAuthBearerLoginModule.OAUTHBEARER_MECHANISM.equals(saslMechanism)) {
            throw new IllegalArgumentException("sasl.mechanism must be OAUTHBEARER for this handler, was " + saslMechanism);
        }
        Object protocol = configs.get(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG);
        if (protocol == null || !"SASL_SSL".equalsIgnoreCase(protocol.toString().trim())) {
            throw new IllegalArgumentException("security.protocol must be SASL_SSL, so the bearer token only travels over TLS; was " + protocol);
        }
        this.scope = "https://" + eventHubsHost(configs.get(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG)) + "/.default";
        String clientId = env.apply("AZURE_CLIENT_ID");
        this.principal = clientId == null || clientId.isBlank() ? DEFAULT_PRINCIPAL : clientId.trim();
        this.credential = credentialFactory.get();
        log.info("Event Hubs sign-in by managed identity: scope {}, identity {}", scope, principal);
    }

    /** The one Event Hubs host in bootstrap.servers, lower-cased; anything else is refused. */
    static String eventHubsHost(Object bootstrapServers) {
        List<?> servers = bootstrapServers instanceof List<?> list ? list
                : bootstrapServers == null ? List.of() : List.of(bootstrapServers.toString().split(","));
        List<String> hosts = servers.stream().map(Object::toString).map(String::trim).filter(s -> !s.isEmpty()).toList();
        if (hosts.size() != 1) {
            throw new IllegalArgumentException("bootstrap.servers must name exactly one Event Hubs namespace, had " + hosts.size());
        }
        String host = hosts.get(0).toLowerCase(Locale.ROOT);
        int scheme = host.indexOf("://");
        if (scheme >= 0) {
            host = host.substring(scheme + 3);
        }
        int port = host.lastIndexOf(':');
        if (port >= 0) {
            host = host.substring(0, port);
        }
        if (!host.endsWith(EVENT_HUBS_DOMAIN) || host.length() == EVENT_HUBS_DOMAIN.length()) {
            throw new IllegalArgumentException("bootstrap.servers must be an Event Hubs namespace (*" + EVENT_HUBS_DOMAIN + "), was " + host);
        }
        return host;
    }

    @Override
    public void handle(Callback[] callbacks) throws IOException, UnsupportedCallbackException {
        for (Callback callback : callbacks) {
            if (!(callback instanceof OAuthBearerTokenCallback tokenCallback)) {
                throw new UnsupportedCallbackException(callback);
            }
            tokenCallback.token(fetch());
        }
    }

    private EntraToken fetch() throws IOException {
        AccessToken token;
        try {
            token = credential.getTokenSync(new TokenRequestContext().addScopes(scope));
        } catch (RuntimeException e) {
            throw new IOException("Entra token request for " + scope + " failed (" + e.getClass().getSimpleName() + ")", e);
        }
        if (token == null || token.getToken() == null || token.getExpiresAt() == null) {
            throw new IOException("Entra token request for " + scope + " returned no token");
        }
        log.info("Event Hubs token acquired, expires {}", token.getExpiresAt());
        return new EntraToken(token.getToken(), token.getExpiresAt().toInstant().toEpochMilli(), scope, principal,
                System.currentTimeMillis());
    }

    @Override
    public void close() {
        // DefaultAzureCredential holds nothing to release.
    }
}
