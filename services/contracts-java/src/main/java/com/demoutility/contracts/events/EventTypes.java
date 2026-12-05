package com.demoutility.contracts.events;

/** CloudEvents {@code type} and {@code source} values (contracts/events/*.schema.json). */
public final class EventTypes {
  public static final String SERVICE_REQUEST_REQUESTED = "com.demoutility.service-request.requested.v1";
  public static final String SERVICE_REQUEST_CONFIRMED = "com.demoutility.service-request.confirmed.v1";
  public static final String SERVICE_REQUEST_REJECTED = "com.demoutility.service-request.rejected.v1";
  public static final String PAYMENT_POSTED = "com.demoutility.payment.posted.v1";

  public static final String SOURCE_ACCOUNT_SERVICE = "/account-service";
  public static final String SOURCE_MOCK_CIS = "/mock-cis";
  public static final String SOURCE_PAYMENT_PROCESSOR = "/payment-processor";

  private EventTypes() {}
}
