package com.demoutility.contracts.events;

import com.demoutility.contracts.events.Enums.Delivery;
import com.demoutility.contracts.events.Enums.FinalReading;
import com.demoutility.contracts.events.Enums.RequestType;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;

/**
 * {@code service-request.requested.v1} data: THIN by design (ADR-008). No address, phone or note:
 * the Mock CIS fetches the details from GET /internal/service-requests/{requestId}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServiceRequestRequested(
    String requestId,
    String accountId,
    RequestType type,
    Instant submittedAt,
    boolean notifyEmail,
    Stop stop,
    Start start,
    FinalBill finalBill,
    FinalReading finalReading,
    Boolean hasMeterAccess) implements AccountScoped {

  public record Stop(String serviceAddressId, LocalDate date) {}

  public record Start(LocalDate date) {}

  public record FinalBill(Delivery delivery) {}
}
