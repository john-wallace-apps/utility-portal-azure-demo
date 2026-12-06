# NIS-17 counsel: Architect (plan v1, board commit 4a8ddd2)

## My read

The shape is right: a thin event, a lookup when the event is consumed (ADR-008), a work queue (ADR-007), decide-once by a conditional update with the outbox row in the same transaction, the shared `services/messaging` and `ServiceTokens` reused rather than copied, every route under the NIS-16 gate. The seams it crosses are ratified: the events, `account-internal`, the `/ops/**` paths in `account-api`, and the `payment_ops` grant. One step crosses a seam the plan does not treat as one, and two facts get a second home.

1. **The V2 `cis_order_number_seq` is a gated contract change, on a path another lane owns.** database.md:11 says a schema change after ratification "takes a new `V<n>__` migration and a contract card (a gated step)". lanes.md:12 gives "Flyway migrations under every service" to Data. NIS-37 (Data: tighten the V2 checks) has John's go-ahead (2026-12-06 00:08) for one `V2__` per schema, cis included (its F4), so two `V2__` files would break Flyway (Investigator #5). The frame is wrong here: the plan adds a new holder of state that it does not need. The ratified pattern is `requestId ^SR-[0-9]{5,}$` (envelope.schema.json:23) and `cisOrderNumber ^CIS-[0-9]+$`, so `"CIS-8" + digits(requestId)` gives SR-10482 → CIS-810482. It is deterministic, so a retry always gets the same number, as `EventIds` does for event ids. It can never collide with the seed's 77xxxx numbers, and it needs no DDL, no gate, no Data dependency and no database.md edit. About 3 lines instead of a migration plus a test.
2. **notifyEmail gets a second, weaker home.** The event carries the resolved boolean (required). `payload->>'notifyEmail'` reads an optional key and returns NULL when the customer did not send it (Investigator #14). Defaulting it in SQL would copy account-service's `asBoolean(true)` rule. That makes three places deciding one value; with no forest signal it grades **MINOR**, fixed in the card. When consuming, write the event's `notifyEmail` into the stored details (it is a `ServiceRequestDetails` field, so `details` stays valid) and read it from there.
3. **Two Azure risks in the lookup.** (a) A wrong `ACCOUNT_SERVICE_INTERNAL_URL` returns 404, for example a doubled `/internal` base path or Container Apps ingress answering for a missing app. The plan sends every 404 to the DLT, so the likeliest Monday misconfiguration would dead-letter every demo request, and nothing replays them. Treat a 404 as `Refused` only when it is the contract's problem (account-service's `type` "not-found", ServiceRequestController:76); any other 404, and a failed token request, is `LookupUnavailable`. NIS-47 F3 has the same flaw in `CisClient`, so note it there. (b) Step 8 sends the env names to Platform for compose, but nobody to Deploy for the Azure Container App. Put the env list (and the internal-ingress URL) on NIS-25 (Azure Bicep and azd). `ACCOUNT_INTERNAL_CLIENT_SECRET` survives Azure exactly as account-service's `CIS_CLIENT_SECRET` does: a Key Vault reference until the NIS-26 switch (Entra registrations). That is acceptable, and the plan should say so.

Smaller points. The reason given for 401/403 being transient is wrong for 403 (NIS-47 F2). Keep the choice on its real merit: a misconfigured identity should stall the partition, not eat requests. Record it on the card as this card's reading of events.md's "5xx or timeout"; it is not a contract change. `GET /ops/payment-runs` also takes `limit` (1-50; Investigator #16). The OutboxDrain twin is fine at two copies (payment-processor drains inline), but the plan's reason is wrong: messaging already pulls in spring-context through spring-kafka.

**Dead-letter summary split (option a): I agree.** Returning `emails.count: 0` before NIS-18 (Notification Worker) exists would be a lie the contract cannot express. For the follow-up card, the frame to test is whether to count through Azure Monitor's `DeadletteredMessages` metric with the managed identity rather than a peek-only SAS Listen key. That needs no new secret, touches no message that holds an email address, and is native Azure. My guess: it fits the dev namespace too.

**Frame, what I tried.** A fat event instead of the lookup: ADR-008 settles it; the frame holds. A two-phase item: the plan rightly rejects it. The clerk's reasonText kept for ops only: the contract calls `WorkItem.rejection.reasonText` "Customer-facing" (openapi:1118). That contradiction belongs to NIS-50 (gated, in Later). The portal sends canned text anyway (queries.ts:40), so the frame holds until then. cisOrderNumber: the frame does not hold (point 1).

## Smallest right version

Plan v1 minus the V2 migration and the database.md edit, plus the three fixes below. Net change: about -20 lines; the band stays L.

## Slope

Neutral to slightly better. It adds no new mechanism, and dropping the sequence removes one. Grade **MINOR** (notifyEmail; the status strings, as the plan says).

## Recommendation (ranked)

1. Drop the V2 sequence: derive `CIS-8<digits of requestId>`. If John wants a real sequence instead, it goes in NIS-37's V2 (Data, already approved), and NIS-17 depends on NIS-37.
2. One home for notifyEmail: the event's value, stored into the details when consumed.
3. A lookup 404 goes to the DLT only when it is the contract's not-found problem, and token failures are transient. Send the env list to Deploy on NIS-25.

## What would change my mind

On 1: if NIS-37 lands first and John wants order numbers that look sequential on screen, put the sequence in that V2 and make NIS-17 depend on it. On 3a: if account-service returned the same problem for an unmapped path as for an unknown id, matching the problem would not separate them; then check `title` or a JSON `code` instead. I have not run account-service to see what an unmapped path returns.
