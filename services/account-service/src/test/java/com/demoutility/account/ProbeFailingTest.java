package com.demoutility.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// NIS-3 THROWAWAY PROBE (never merged): a deliberately failing test, so CI must go red.
class ProbeFailingTest {
  @Test
  void ciGoesRedOnAFailingTest() {
    assertEquals(1, 2, "NIS-3 probe: this failure is deliberate");
  }
}
