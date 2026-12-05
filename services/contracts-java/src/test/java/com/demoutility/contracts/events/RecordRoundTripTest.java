package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * AC #2: the Java records ARE the schemas' shapes. Each valid fixture is read strictly into its record
 * (an unknown property fails) and written back; the output must equal the fixture, so a record that
 * drops or renames a field fails here.
 */
class RecordRoundTripTest {
  private static final Map<String, TypeReference<?>> TYPES = Map.of(
      "service-request.requested.v1", new TypeReference<CloudEvent<ServiceRequestRequested>>() {},
      "service-request.confirmed.v1", new TypeReference<CloudEvent<ServiceRequestConfirmed>>() {},
      "service-request.rejected.v1", new TypeReference<CloudEvent<ServiceRequestRejected>>() {},
      "payment.posted.v1", new TypeReference<CloudEvent<PaymentPosted>>() {});

  @TestFactory
  Stream<DynamicTest> everyValidFixtureRoundTrips() {
    return Contracts.EVENTS.stream().flatMap(e -> Contracts.fixtures(e, "valid-").stream()
        .map(p -> DynamicTest.dynamicTest(e + "/" + p.getFileName(), () -> roundTrip(e, p))));
  }

  private static void roundTrip(String event, Path fixture) throws Exception {
    JsonNode original = Contracts.json(fixture);
    Object record = Contracts.STRICT.readValue(fixture.toFile(), TYPES.get(event));
    JsonNode written = Contracts.STRICT.valueToTree(record);
    assertThat(written).isEqualTo(original);
    assertThat(Contracts.schema(event).validate(written)).isEmpty();
  }

  @Test
  void aRejectionBuiltWithOfCarriesTheCannedTextAndValidates() {
    ServiceRequestRejected data = ServiceRequestRejected.of("SR-10482", "0000-1234-56", RequestType.MOVE,
        true, Instant.parse("2026-12-04T14:16:40Z"), RejectReasonCode.DATE_UNAVAILABLE);
    CloudEvent<ServiceRequestRejected> event = CloudEvent.of(EventIds.requestRejected("SR-10482"),
        EventTypes.SOURCE_MOCK_CIS, EventTypes.SERVICE_REQUEST_REJECTED, "SR-10482",
        Instant.parse("2026-12-04T14:16:40Z"), "00-7f3a9c210b6e4d2a9c5b1e8f3a7d6c40-b7ad6b7169203331-01",
        "0000-1234-56", data);
    assertThat(data.reasonText()).isEqualTo(RejectReasonCode.DATE_UNAVAILABLE.customerText());
    assertThat(Contracts.schema("service-request.rejected.v1").validate(Contracts.STRICT.valueToTree(event))).isEmpty();
  }
}
