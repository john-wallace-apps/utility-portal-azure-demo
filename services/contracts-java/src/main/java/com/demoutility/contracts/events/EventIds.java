package com.demoutility.contracts.events;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * Deterministic event ids (RFC 9562 UUID v5), so a producer that republishes after a crash or a
 * lost response produces the SAME id, and consumers (which de-duplicate on id) apply it once.
 * One home for every producer: never derive these ids elsewhere, and never mint a fresh random id
 * for an event that already has an outbox row (use ON CONFLICT (id) DO NOTHING).
 */
public final class EventIds {
  /** Fixed for this system; changing it changes every id and breaks de-duplication. */
  public static final UUID NAMESPACE = UUID.fromString("6f0d3c2a-9b1e-4f5a-8c7d-2e4b6a8d0c13");

  /** payment.posted: one event per payment id, ever. */
  public static String paymentPosted(String paymentId) {
    return v5(EventTypes.PAYMENT_POSTED + ":" + paymentId).toString();
  }

  /** service-request.confirmed: one decision per request. */
  public static String requestConfirmed(String requestId) {
    return v5(EventTypes.SERVICE_REQUEST_CONFIRMED + ":" + requestId).toString();
  }

  /** service-request.rejected: one decision per request. */
  public static String requestRejected(String requestId) {
    return v5(EventTypes.SERVICE_REQUEST_REJECTED + ":" + requestId).toString();
  }

  static UUID v5(String name) {
    try {
      MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
      ByteBuffer ns = ByteBuffer.allocate(16)
          .putLong(NAMESPACE.getMostSignificantBits())
          .putLong(NAMESPACE.getLeastSignificantBits());
      sha1.update(ns.array());
      byte[] hash = sha1.digest(name.getBytes(StandardCharsets.UTF_8));
      hash[6] = (byte) ((hash[6] & 0x0f) | 0x50); // version 5
      hash[8] = (byte) ((hash[8] & 0x3f) | 0x80); // IETF variant
      ByteBuffer b = ByteBuffer.wrap(hash, 0, 16);
      return new UUID(b.getLong(), b.getLong());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-1 is required by the JDK", e);
    }
  }

  private EventIds() {}
}
