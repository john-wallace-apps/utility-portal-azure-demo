package com.demoutility.contracts.events;

import com.demoutility.contracts.events.Enums.ConfirmedBy;
import com.demoutility.contracts.events.Enums.RequestType;
import java.time.Instant;

/** {@code service-request.confirmed.v1} data. Event id: {@link EventIds#requestConfirmed}. */
public record ServiceRequestConfirmed(
    String requestId,
    String accountId,
    RequestType type,
    boolean notifyEmail,
    Instant confirmedAt,
    ConfirmedBy confirmedBy,
    String cisOrderNumber) implements AccountScoped {}
