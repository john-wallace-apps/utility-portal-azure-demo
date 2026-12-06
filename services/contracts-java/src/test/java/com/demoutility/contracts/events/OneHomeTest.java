package com.demoutility.contracts.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.demoutility.contracts.events.Enums.Delivery;
import com.demoutility.contracts.events.Enums.FinalReading;
import com.demoutility.contracts.events.Enums.PaymentMethod;
import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.demoutility.contracts.events.Enums.RequestType;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Facts held in more than one place are compared here: topics.json, the OpenAPI enums, the schemas. */
class OneHomeTest {

  @Test
  void topicsMatchTopicsJson() {
    JsonNode t = Contracts.json("events/topics.json");
    assertThat(t.get("partitions").asInt()).isEqualTo(Topics.PARTITIONS);
    assertThat(t.get("deadLetterSuffix").asText()).isEqualTo(Topics.DEAD_LETTER_SUFFIX);
    List<String> names = new ArrayList<>();
    t.get("topics").forEach(topic -> {
      names.add(topic.get("name").asText());
      assertThat(topic.get("key").asText()).as(topic.get("name").asText() + " key").isEqualTo("accountId");
    });
    assertThat(names).isEqualTo(Topics.ALL);
  }

  @Test
  void enumsMatchTheAccountApiAndTheEventSchemas() {
    JsonNode s = Contracts.openApi().at("/components/schemas");
    assertThat(values(s.at("/RequestType/enum"))).isEqualTo(names(RequestType.values()));
    assertThat(values(s.at("/RequestStatus/enum"))).isEqualTo(names(Enums.RequestStatus.values()));
    assertThat(values(s.at("/TimelineStep/properties/step/enum"))).isEqualTo(names(Enums.RequestStatus.values()));
    assertThat(values(s.at("/RejectReasonCode/enum"))).isEqualTo(names(RejectReasonCode.values()));
    assertThat(values(s.at("/PaymentMethod/enum"))).isEqualTo(names(PaymentMethod.values()));
    assertThat(values(s.at("/FinalReading/enum"))).isEqualTo(names(FinalReading.values()));
    assertThat(values(s.at("/FinalBill/properties/delivery/enum"))).isEqualTo(names(Delivery.values()));

    JsonNode env = Contracts.json("events/envelope.schema.json");
    assertThat(values(env.at("/$defs/requestType/enum"))).isEqualTo(names(RequestType.values()));
    JsonNode req = Contracts.json("events/service-request.requested.v1.schema.json").at("/properties/data/properties");
    assertThat(values(req.at("/finalReading/enum"))).isEqualTo(names(FinalReading.values()));
    assertThat(values(req.at("/finalBill/properties/delivery/enum"))).isEqualTo(names(Delivery.values()));
    JsonNode rej = Contracts.json("events/service-request.rejected.v1.schema.json").at("/properties/data/properties");
    assertThat(values(rej.at("/reasonCode/enum"))).isEqualTo(names(RejectReasonCode.values()));
    assertThat(values(rej.at("/reasonText/enum")))
        .isEqualTo(Arrays.stream(RejectReasonCode.values()).map(RejectReasonCode::customerText).toList());
    JsonNode pay = Contracts.json("events/payment.posted.v1.schema.json").at("/properties/data/properties");
    assertThat(values(pay.at("/method/enum"))).isEqualTo(names(PaymentMethod.values()));
  }

  /**
   * Each reason code with ITS text, not just the two lists in the same order (UI's ask on NIS-17): the
   * rejected schema's if/then for a code must name exactly that code's customerText, for all four codes.
   */
  @Test
  void eachRejectReasonCodeIsPairedWithItsOwnText() {
    JsonNode data = Contracts.json("events/service-request.rejected.v1.schema.json").at("/properties/data");
    java.util.Map<String, String> paired = new java.util.HashMap<>();
    data.get("allOf").forEach(rule -> {
      JsonNode code = rule.at("/if/properties/reasonCode/const");
      JsonNode text = rule.at("/then/properties/reasonText/const");
      if (code.isTextual() && text.isTextual()) {
        assertThat(paired.put(code.asText(), text.asText())).as("one rule per code: " + code.asText()).isNull();
      }
    });
    assertThat(paired).hasSize(RejectReasonCode.values().length);
    for (RejectReasonCode c : RejectReasonCode.values()) {
      assertThat(paired.get(c.name())).as(c.name()).isEqualTo(c.customerText());
    }
  }

  private static List<String> values(JsonNode array) {
    assertThat(array.isArray()).as("enum present").isTrue();
    List<String> out = new ArrayList<>();
    array.forEach(v -> out.add(v.asText()));
    return out;
  }

  private static List<String> names(Enum<?>[] values) {
    return Arrays.stream(values).map(Enum::name).toList();
  }
}
