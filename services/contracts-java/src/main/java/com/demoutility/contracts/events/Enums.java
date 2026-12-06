package com.demoutility.contracts.events;

/**
 * Enumerations shared with the account API (contracts/account-api.openapi.yaml); a test compares
 * each with the OpenAPI enum and the JSON Schema enum.
 */
public final class Enums {
  public enum RequestType { START, STOP, MOVE }

  /**
   * A service request's status, in timeline order (account-api RequestStatus, database.md's check).
   * CONFIRMED and REJECTED are the decided (closed) statuses; a decided request never changes again.
   */
  public enum RequestStatus {
    SUBMITTED, CHECKED, SENT_TO_BILLING, CONFIRMED, REJECTED;

    public boolean decided() {
      return this == CONFIRMED || this == REJECTED;
    }
  }

  public enum FinalReading { REMOTE, ON_SITE }

  public enum Delivery { MAIL, EMAIL }

  public enum ConfirmedBy { AUTO, CLERK }

  public enum PaymentMethod { BANK_BILL_PAY, ACH, LOCKBOX }

  /**
   * Reject reasons, each with its canned customer-facing text (John, 2026-12-05: no clerk free text
   * in events). The text is what the Status timeline shows.
   */
  public enum RejectReasonCode {
    ADDRESS_NOT_SERVICEABLE("We don't provide gas service at that address."),
    DATE_UNAVAILABLE("We can't schedule service on that date. Please choose another date."),
    ACCOUNT_ISSUE("There's an issue with your account. Please call us."),
    OTHER("We couldn't complete this request. Please call us.");

    private final String customerText;

    RejectReasonCode(String customerText) {
      this.customerText = customerText;
    }

    public String customerText() {
      return customerText;
    }
  }

  private Enums() {}
}
