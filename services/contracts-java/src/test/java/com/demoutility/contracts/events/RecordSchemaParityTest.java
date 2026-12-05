package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.demoutility.contracts.events.Enums.Delivery;
import com.demoutility.contracts.events.Enums.FinalReading;
import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Class 4 on the path producers actually take: the Java records. Every record component (nested
 * records too) must be a property of its schema, so a field added to a record but not to the schema,
 * which PrivacyAllowlistTest would never see, fails here. A fully populated record must also validate.
 */
class RecordSchemaParityTest {
  private static final Map<Class<?>, String> RECORDS = Map.of(
      ServiceRequestRequested.class, "service-request.requested.v1",
      ServiceRequestConfirmed.class, "service-request.confirmed.v1",
      ServiceRequestRejected.class, "service-request.rejected.v1",
      PaymentPosted.class, "payment.posted.v1");

  @Test
  void everyRecordComponentIsASchemaProperty() {
    List<String> missing = new ArrayList<>();
    RECORDS.forEach((type, event) -> compare(type,
        Contracts.json("events/" + event + ".schema.json").at("/properties/data"), event + ": data", missing));
    assertThat(missing).as("record components with no schema property").isEmpty();
  }

  private static void compare(Class<?> type, JsonNode schema, String path, List<String> missing) {
    for (RecordComponent c : type.getRecordComponents()) {
      JsonNode prop = schema.path("properties").path(c.getName());
      if (prop.isMissingNode()) {
        missing.add(path + "." + c.getName());
      } else if (c.getType().isRecord()) {
        compare(c.getType(), prop, path + "." + c.getName(), missing);
      }
    }
  }

  @Test
  void aFullyPopulatedRequestedRecordValidates() {
    ServiceRequestRequested every = new ServiceRequestRequested("SR-10482", "0000-1234-56", RequestType.MOVE,
        Instant.parse("2026-12-04T14:14:05Z"), true,
        new ServiceRequestRequested.Stop("SA-0001", LocalDate.parse("2026-12-19")),
        new ServiceRequestRequested.Start(LocalDate.parse("2026-12-19")),
        new ServiceRequestRequested.FinalBill(Delivery.EMAIL), FinalReading.REMOTE, true);
    CloudEvent<ServiceRequestRequested> event = CloudEvent.of("5f0c6a2e-8d3b-4c1a-9e7f-2b6d4a8c1e03",
        EventTypes.SOURCE_ACCOUNT_SERVICE, EventTypes.SERVICE_REQUEST_REQUESTED, "SR-10482",
        Instant.parse("2026-12-04T14:15:02Z"), "00-7f3a9c210b6e4d2a9c5b1e8f3a7d6c40-b7ad6b7169203331-01",
        "0000-1234-56", every);
    assertThat(Contracts.schema("service-request.requested.v1").validate(Contracts.STRICT.valueToTree(event)))
        .isEmpty();
  }

  @Test
  void aConsumerReadingOtherCannedWordingNeverRefusesTheEvent() throws Exception {
    ObjectNode event = (ObjectNode) Contracts.json(
        "events/fixtures/service-request.rejected.v1/valid-address-not-serviceable.json");
    ((ObjectNode) event.get("data")).put("reasonText", "Older wording from another producer version.");
    CloudEvent<ServiceRequestRejected> read = Contracts.STRICT.copy()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .readValue(event.traverse(), new com.fasterxml.jackson.core.type.TypeReference<CloudEvent<ServiceRequestRejected>>() {});
    assertThat(read.data().reasonText()).isEqualTo(RejectReasonCode.ADDRESS_NOT_SERVICEABLE.customerText());
  }

  @Test
  void aRejectionRefusesClerkTextThroughTheConstructor() {
    assertThatThrownBy(() -> new ServiceRequestRejected("SR-10482", "0000-1234-56", RequestType.MOVE, true,
        Instant.parse("2026-12-04T14:16:40Z"), RejectReasonCode.ADDRESS_NOT_SERVICEABLE,
        "Sorry, 118 Lakeview Drive is outside our area."))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageNotContaining("Lakeview");
  }
}
