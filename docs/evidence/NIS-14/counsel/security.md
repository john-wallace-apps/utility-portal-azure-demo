# NIS-14 counsel: Compliance and security

Plan: card at 83e159a. Read against wt/NIS-14 (c3aa0a8), origin/main (f2572bc, NIS-19 merged), the
three contracts and the Investigator's report (taken as fact, notably #3, #5, #6).

## My read

The class-2 spine is right. The account comes only from CurrentAccount. Every query binds account_id.
Idempotency is looked up by (token account, key). An unknown or foreign serviceAddressId gives one
byte-identical 422. A results event must match the stored request's account. /internal is never
routed by nginx (local/nginx default.conf.template:47-48), and the decoder refuses other services'
audiences. Secrets: nothing new. Kafka is PLAINTEXT locally with no credential. Event Hubs auth in
Azure stays overridable by env (SPRING_KAFKA_PROPERTIES_*), so nothing gets hard-coded now. Three
places would weaken guards that already exist, and each is cheap to fix now.

## Changes, ranked (about 50 lines in all)

1. **/me must read roles from ONE claim path, not two (class 2, rule inheritance).** The plan reads
   "`realm_access.roles` or `roles`". AudienceAndRole's rule is one path per environment
   (JWT_ROLE_CLAIM), so that a claim in a second place can never grant a role. /me grants nothing on
   the server today. But the portal routes its ops screens on /me's roles, and a second parser is the
   copy that the next ops check will reuse. The contract's "the provider's claim" is met by the
   configured path. Fix: make `AudienceAndRole.roles(jwt)` (package-private now) a public helper in
   service-security, and have /me filter its result to customer and ops-admin. Test: a token whose
   role sits only in the unconfigured path shows no roles. About 10 lines. Also keep the /me matcher's
   audience check (account-api), and test that a Mock CIS token (audience account-internal) gets 403
   on /me. The decoder accepts that audience, so this matcher is the only thing that stops it.
2. **Carry the log hygiene along with the relay, and add it on the consumer side (class 4).** The
   quiet `ProducerListener` (NIS-19 F7) is a bean in ProcessorConfig, not in OutboxRelay
   (Investigator #3). Lifting only the class puts account-service back on Spring Kafka's default
   listener, which logs the key and payload when a send fails. The listener should live in
   `services/outbox` and apply to every KafkaTemplate, the DLT recoverer's included.
   - Consumers take a `String` and parse it themselves (as planned), so Spring's conversion message,
     which embeds the payload, never fires.
   - Jackson value errors ("from String \"…\"") are rethrown with the event id only.
   - The DLT's `kafka_dlt-exception-message` and stacktrace headers then carry no values.
   - Extend LogSafetyTest with a poison event and a failed relay send.

   About 30 lines. Today the events are thin, so the leak is small. This keeps it small when a field
   is added.
3. **AC #6's "cis.internal token is 403" needs its token named, and the decoder must not widen.** A
   real Mock CIS token for cis-internal (audience cis-internal) is **401** at account-service's
   decoder, not 403 (SecurityConfig: audiences [account-api, account-internal]). Write two tests:
   audience account-internal with role cis.internal gives 403, and audience cis-internal gives 401.
   An implementer chasing a literal 403 by adding cis-internal to the decoder would widen class 2.
   Never do that. Send the wording to NIS-41. Size: test names only.

## Endorsed as planned (no change)

Identical 422; key scoped by account; the canonical comparison; 422 messages that echo no values; the
internal response never logged; the results-to-request account check before anything is applied; a
client-supplied traceparent accepted only when it matches the pattern (worst case, two traces get
joined; no data crosses).

## Notes for other holders (not this card)

- **Platform, Azure infra:** APIM must not route `/internal/**`, as nginx already refuses it. On Event
  Hubs, Send on `payments` goes only to payment-processor's identity, and Send on
  `service-requests` only to account-service's. Once that holds, the PAYMENT feed rows rest on the
  hub's RBAC: the envelope guard checks only that the event agrees with itself, not who sent it.
- If we do nothing about the RBAC: any identity able to send could write payment rows into any
  account's feed. That is integrity, not disclosure, since the rows carry no PII.

## Slope and split

Slope: flat. The relay lift removes a second copy of a class-3 mechanism. Change 1 removes a second
role parser instead of adding one. Split (option b): neutral for security. Every class-2 surface (POST,
GET, /internal, /me) is in the first half either way, so the review weight on auth does not shrink.

## What would change my mind

- On change 1: if the portal reads its roles from the token itself, not from /me, and no server code
  will ever reuse /me's roles. Then two paths are display-only, and the change drops to a DROP-grade
  cleanup.
- On change 2: if Spring Kafka 3.x's DefaultErrorHandler and recoverer are shown, by a test, to log
  only topic-partition@offset, and the DLT headers are accepted as is. Then only the producer
  listener lift remains.
