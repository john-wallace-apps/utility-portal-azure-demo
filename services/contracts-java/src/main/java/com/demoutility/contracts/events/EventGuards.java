package com.demoutility.contracts.events;

/** Checks every consumer applies before acting on an event. */
public final class EventGuards {

  /** Thrown when an event's envelope account differs from its data's account: never apply it. */
  public static final class AccountMismatchException extends RuntimeException {
    public AccountMismatchException(String eventId) {
      // Ids only: never account numbers or payload content in the message (class 4).
      super("Event " + eventId + ": envelope accountid differs from data.accountId; send to the dead-letter topic");
    }
  }

  /**
   * The envelope's {@code accountid} (also the Kafka key) must equal {@code data.accountId}. A producer
   * bug that mixes them would otherwise put one account's event on another account's feed.
   */
  public static void requireAccountMatch(CloudEvent<? extends AccountScoped> event) {
    if (!event.accountid().equals(event.data().accountId())) {
      throw new AccountMismatchException(event.id());
    }
  }

  private EventGuards() {}
}
