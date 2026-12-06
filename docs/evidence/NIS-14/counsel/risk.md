# NIS-14 counsel: Risk steward (plan mode, 2026-12-05)

Plan: card at 83e159a. Facts from the Investigator's report (its corrections taken as fact: NIS-19 merged as f2572bc, so this card does the relay switch; no contracts-java RequestStatus; /me's contract says "realm_access.roles or roles").

## My read

The plan's class-2 and class-4 spine is sound: account only from the token, every query binds account_id, idempotency looked up by (token account, key), one byte-identical 422, a thin event from contracts-java, a 404 for a foreign id, the internal endpoint behind audience AND role. What can not be undone here is narrow: the event on the wire (Mock CIS and the Notification Worker act on it), the processed_event consumer names, and what lands in logs. Walking the failures, three gaps remain; one touches the never-exempt class.

## Findings (ranked)

1. **Class 2: /me must read roles from the ONE configured claim path, not "realm_access.roles or roles".** The portal gates the ops console on `/me` roles (apps/portal/src/auth/session.tsx:44, `roles.includes('ops-admin')`). If /me also reads a top-level `roles` claim, a second place can grant `ops-admin` to the screen, which is exactly what AudienceAndRole's javadoc forbids ("never from several, so a user-editable claim in a second place can never grant a role"). Failure: a token carrying `roles: ["ops-admin"]` beside a customer's `realm_access.roles` (a Keycloak attribute mapper, or Entra in Azure where the path differs) shows a non-ops-admin the ops console; the ops APIs still 403, but class 2 names the screen. Fix, small (~15 lines): expose AudienceAndRole's claim reader (one static method in service-security) and use it, with `JWT_ROLE_CLAIM`, for both the /me matcher and the /me body. The contract's "or" then reads as "per provider", which it already is (Keycloak locally, Entra in Azure); no contract change. Test: a token with ops-admin only under the other path gets no ops-admin in /me; delete the guard, watch it fail. **Never-exempt: goes to John as fix here (my recommendation) or a high card.**

2. **A decided request must stay decided; processed_event does not cover it.** confirmed and rejected ids are UUID v5 of type + requestId (events.md), so a CONFIRMED and a later REJECTED for the same request have DIFFERENT ids and both pass processed_event. Chain: the relay re-sends `requested` (at-least-once; any send failure in a 100-row batch re-sends the rows already acked); if the Mock CIS processes it twice, its second pass may reject ("open request exists") and Account Service flips CONFIRMED to REJECTED on the customer's Status page. Fix: the decision UPDATE is `WHERE status NOT IN OpenRequests.CLOSED_STATUSES` (zero rows: record processed_event, skip effect, log ids), and the activity upsert follows only when that update changed a row. Same for the relay hook's activity upsert: today the plan conditions the status and step, not the activity row, so a late relay could set the feed back to SENT_TO_BILLING after CONFIRMED. Test: CONFIRMED then a distinct-id REJECTED gives one status change; guard deleted, test fails. Tell NIS-17 (Mock CIS) to de-duplicate `requested` on its event id (the outbox row id). ~10 lines plus a test.

3. **AC #3's test misses the real window.** "Not draining, then a fresh relay" only proves an unpublished row is published later; the risky window is send ACKED, then the transaction lost (crash, or a later row's failure rolling back the batch's published_at and hook). Test that: a KafkaTemplate wrapper (or hook) that throws after the first ack, then a fresh drain; assert the event is on the topic twice with the SAME id (the outbox id) and the request reaches SENT_TO_BILLING once with one step. Delete the "published_at only after the ack" ordering, or mint a fresh id, and watch it fail. Same size as the planned test.

## Smaller notes (no new mechanism)

- **The relay switch carries the quiet ProducerListener.** It is a bean in payment-processor's ProcessorConfig, not in OutboxRelay. Move it into services/outbox (or a factory it exposes) so account-service gets it too and payment-processor keeps it; RelayAndLogsTest moves unchanged except its import. Events are thin, so this is cheap hygiene, not a class-4 hole.
- **Class 4 on the new POST body:** extend LogSafetyTest with a sentinel address/phone in a mistyped field (a 400 parse error) and in a 422 field, and on the internal response path. ProblemAdvice already builds nothing from messages; the test keeps it so.
- **Concurrent duplicate:** catch only the `service_request_idempotency` constraint, re-read in a NEW transaction (Postgres aborted the first), and re-read by (token account, key), never key alone.
- **Internal endpoint's four tests:** mint the customer token WITH audience account-internal so it exercises the role guard, and an account-api token with account.internal so it exercises the audience guard; delete each guard separately.

## Against ceremony

Deletion proofs belong on the class-2 guards, idempotency scope, processed_event, the terminal-state guard and the account mismatch. Activity order and limit, /me role filtering for display, DEMO_ZONE and the seed fixes are easily undone: test at completion, no deletion proof. Splitting the card (option b) buys nothing on risk; every guard above lives in one half or the other either way.

## Slope

Net delete on the risky mechanism (two relays to one). Findings 1 and 2 reuse homes that exist (AudienceAndRole's claim path, OpenRequests' closed set), adding no new rule.

## What would change my mind

On 1: proof the portal does not gate ops screens on /me roles (it does today), or that the provider can never emit both claims. On 2: a contract rule that the Mock CIS emits at most one result per request regardless of duplicates, enforced by a test on its side.
