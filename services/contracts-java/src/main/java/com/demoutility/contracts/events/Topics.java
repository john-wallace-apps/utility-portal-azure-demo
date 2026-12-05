package com.demoutility.contracts.events;

import java.util.List;

/**
 * Topic names, as contracts/events/topics.json (the one home) lists them; a test checks this class
 * against that file. Every topic is keyed by account id. Producers and consumers create nothing
 * ad hoc: the six topics (three plus their dead-letter topics) are created from topics.json.
 */
public final class Topics {
  public static final String SERVICE_REQUESTS = "service-requests";
  public static final String SERVICE_REQUEST_RESULTS = "service-request-results";
  public static final String PAYMENTS = "payments";
  public static final List<String> ALL = List.of(SERVICE_REQUESTS, SERVICE_REQUEST_RESULTS, PAYMENTS);

  public static final int PARTITIONS = 3;
  public static final String DEAD_LETTER_SUFFIX = ".dlt";

  /** The dead-letter topic for {@code topic}: same partition count, 7-day retention. */
  public static String deadLetter(String topic) {
    return topic + DEAD_LETTER_SUFFIX;
  }

  private Topics() {}
}
