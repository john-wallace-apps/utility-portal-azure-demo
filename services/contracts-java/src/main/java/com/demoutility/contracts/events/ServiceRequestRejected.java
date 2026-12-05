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

  public static ServiceRequestRejected of(String requestId, String accountId, RequestType type,
      boolean notifyEmail, Instant rejectedAt, RejectReasonCode reasonCode) {
    return new ServiceRequestRejected(requestId, accountId, type, notifyEmail, rejectedAt, reasonCode,
        reasonCode.customerText());
  }
}
