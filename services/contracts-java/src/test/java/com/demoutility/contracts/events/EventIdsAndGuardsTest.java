package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.demoutility.contracts.events.Enums.PaymentMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Class 3: deterministic ids are pinned; classes 2 and 4: the account guard refuses a mismatch. */
class EventIdsAndGuardsTest {

  @Test
  void idsAreDeterministicVersion5AndPinned() {
    String id = EventIds.paymentPosted("BANK-20261202-000117");
    assertThat(id).isEqualTo(EventIds.paymentPosted("BANK-20261202-000117"));
    assertThat(java.util.UUID.fromString(id).version()).isEqualTo(5);
    // Pinned: a change to the namespace or the name format would break de-duplication of stored ids.
    assertThat(id).isEqualTo(Contracts.json("events/fixtures/payment.posted.v1/valid-posted.json").get("id").asText());
    assertThat(EventIds.requestConfirmed("SR-10482"))
        .isEqualTo(Contracts.json("events/fixtures/service-request.confirmed.v1/valid-auto.json").get("id").asText());
    assertThat(EventIds.requestRejected("SR-10482"))
        .isEqualTo(Contracts.json("events/fixtures/service-request.rejected.v1/valid-address-not-serviceable.json").get("id").asText());
    assertThat(EventIds.requestConfirmed("SR-10482")).isNotEqualTo(EventIds.requestRejected("SR-10482"));
  }

  @Test
  void accountGuardRefusesAnEventWhoseEnvelopeAndDataDisagree() {
    assertThatThrownBy(() -> EventGuards.requireAccountMatch(payment("0000-1234-56", "0000-4410-77")))
        .isInstanceOf(EventGuards.AccountMismatchException.class)
        .hasMessageNotContaining("0000-");
  }

  @Test
  void accountGuardAcceptsAMatchingEvent() {
    EventGuards.requireAccountMatch(payment("0000-1234-56", "0000-1234-56"));
  }

  private static CloudEvent<PaymentPosted> payment(String envelopeAccount, String dataAccount) {
    PaymentPosted data = new PaymentPosted("BANK-20261202-000117", dataAccount, new BigDecimal("96.20"), "USD",
        LocalDate.parse("2026-12-01"), PaymentMethod.BANK_BILL_PAY, "PAY-20261202.csv",
        "00000000-0000-4000-8000-000000001202", Instant.parse("2026-12-02T07:06:41Z"));
    return CloudEvent.of(EventIds.paymentPosted(data.paymentId()), EventTypes.SOURCE_PAYMENT_PROCESSOR,
        EventTypes.PAYMENT_POSTED, data.paymentId(), data.postedAt(),
        "00-7f3a9c210b6e4d2a9c5b1e8f3a7d6c40-b7ad6b7169203331-01", envelopeAccount, data);
  }
}
