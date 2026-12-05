package com.demoutility.contracts.events;

/** Every event payload belongs to exactly one account. */
public interface AccountScoped {
  String accountId();
}
