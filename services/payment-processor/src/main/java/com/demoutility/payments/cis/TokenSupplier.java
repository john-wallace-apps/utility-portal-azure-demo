package com.demoutility.payments.cis;

/**
 * A bearer token for the CIS. The interim implementation is {@link ClientCredentialsTokens}; it is
 * replaced by service-security's ServiceTokens once NIS-15 lands (one holder for the three CIS callers).
 */
@FunctionalInterface
public interface TokenSupplier {
    String token();
}
