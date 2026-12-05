package com.demoutility.contracts.events;

import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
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

  /**
   * How consumers READ the event (Jackson): the text is rebuilt from the code and whatever text
   * arrived is ignored, so a reader never refuses an event (tolerant reader, events.md) even when a
   * producer runs other canned wording. The refusing check above guards the producer path.
   */
  @JsonCreator
  static ServiceRequestRejected read(@JsonProperty("requestId") String requestId,
      @JsonProperty("accountId") String accountId, @JsonProperty("type") RequestType type,
      @JsonProperty("notifyEmail") boolean notifyEmail, @JsonProperty("rejectedAt") Instant rejectedAt,
      @JsonProperty("reasonCode") RejectReasonCode reasonCode, @JsonProperty("reasonText") String ignored) {
    return of(requestId, accountId, type, notifyEmail, rejectedAt, reasonCode);
  }

  public static ServiceRequestRejected of(String requestId, String accountId, RequestType type,
      boolean notifyEmail, Instant rejectedAt, RejectReasonCode reasonCode) {
    return new ServiceRequestRejected(requestId, accountId, type, notifyEmail, rejectedAt, reasonCode, null);
  }
}
