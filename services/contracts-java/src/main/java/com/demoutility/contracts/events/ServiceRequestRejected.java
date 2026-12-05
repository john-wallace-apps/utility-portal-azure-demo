package com.demoutility.contracts.events;

import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import java.time.Instant;

/**
 * {@code service-request.rejected.v1} data. {@code reasonText} is always the canned text for
 * {@code reasonCode}: build it with {@link #of}. Event id: {@link EventIds#requestRejected}.
 */
public record ServiceRequestRejected(
    String requestId,
    String accountId,
    RequestType type,
    boolean notifyEmail,
    Instant rejectedAt,
    RejectReasonCode reasonCode,
    String reasonText) implements AccountScoped {

  /**
   * Refuses any text but the canned one for the code (John, 2026-12-05): a clerk's typed reason
   * (NIS-4's RejectDecision.reasonText) must never reach an event (class 4). A null text is filled in.
   */
  public ServiceRequestRejected {
    if (reasonCode == null) {
      throw new IllegalArgumentException("reasonCode is required");
    }
    if (reasonText == null) {
      reasonText = reasonCode.customerText();
    } else if (!reasonText.equals(reasonCode.customerText())) {
      throw new IllegalArgumentException(
          "reasonText must be the canned text for " + reasonCode + "; clerk text never goes in an event");
    }
  }

  public static ServiceRequestRejected of(String requestId, String accountId, RequestType type,
      boolean notifyEmail, Instant rejectedAt, RejectReasonCode reasonCode) {
    return new ServiceRequestRejected(requestId, accountId, type, notifyEmail, rejectedAt, reasonCode, null);
  }
}
