package com.demoutility.contracts;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Demo Utility Co.'s business time zone: what "today" means for a requested service date, a payment
 * file's date and a statement month. A business fact, not deployment config, so it is a constant (NIS-14
 * counsel). Other copies of America/New_York still exist (payment-processor, mock-cis, the cis schema,
 * the portal's display) and are carded to move here.
 */
public final class BusinessZone {
  public static final ZoneId ZONE = ZoneId.of("America/New_York");

  /** Today's date in the business zone. */
  public static LocalDate today(Clock clock) {
    return LocalDate.now(clock.withZone(ZONE));
  }

  private BusinessZone() {}
}
