package com.demoutility.contracts.events;

import java.time.Instant;
import java.util.Objects;

/**
 * A CloudEvents 1.0 event in structured JSON mode, as contracts/events/envelope.schema.json defines it.
 * The Kafka record key is {@code accountid}; the record value is this object.
 */
public record CloudEvent<T>(
    String specversion,
    String id,
    String source,
    String type,
    String subject,
    Instant time,
    String datacontenttype,
    String traceparent,
    String accountid,
    T data) {

  public static final String SPEC_VERSION = "1.0";
  public static final String CONTENT_TYPE = "application/json";

  public CloudEvent {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(accountid, "accountid");
    Objects.requireNonNull(data, "data");
  }

  /** Builds an event; {@code id} comes from {@link EventIds} where the producer can republish. */
  public static <T> CloudEvent<T> of(String id, String source, String type, String subject,
      Instant time, String traceparent, String accountId, T data) {
    return new CloudEvent<>(SPEC_VERSION, id, source, type, subject, time, CONTENT_TYPE, traceparent,
        accountId, data);
  }
}
