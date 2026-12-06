package com.demoutility.messaging;

import java.util.Set;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerToken;

/**
 * An Entra access token as Kafka's OAUTHBEARER login wants it. A plain class, not a record: a record's
 * generated toString() would print the bearer token into any log line or test failure that formats it
 * (never-exempt class 1). The value is only ever returned by {@link #value()}.
 */
final class EntraToken implements OAuthBearerToken {

    private final String value;
    private final long lifetimeMs;
    private final String scope;
    private final String principalName;
    private final long startTimeMs;

    EntraToken(String value, long lifetimeMs, String scope, String principalName, long startTimeMs) {
        this.value = value;
        this.lifetimeMs = lifetimeMs;
        this.scope = scope;
        this.principalName = principalName;
        this.startTimeMs = startTimeMs;
    }

    @Override
    public String value() {
        return value;
    }

    @Override
    public Set<String> scope() {
        return Set.of(scope);
    }

    @Override
    public long lifetimeMs() {
        return lifetimeMs;
    }

    @Override
    public String principalName() {
        return principalName;
    }

    @Override
    public Long startTimeMs() {
        return startTimeMs;
    }

    @Override
    public String toString() {
        return "EntraToken[principal=" + principalName + ", scope=" + scope + ", lifetimeMs=" + lifetimeMs + "]";
    }
}
