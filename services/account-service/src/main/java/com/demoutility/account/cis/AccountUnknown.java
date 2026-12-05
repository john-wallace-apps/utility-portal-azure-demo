package com.demoutility.account.cis;

/** The CIS has no account with the token's account id: the identity provider names an account we do not hold. */
public class AccountUnknown extends RuntimeException {

    public AccountUnknown() {
        super("No such account at the CIS", null, false, false);
    }
}
