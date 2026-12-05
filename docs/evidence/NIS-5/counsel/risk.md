# NIS-5 counsel: Risk steward (2026-12-05, plan mode)

Material: the NIS-5 plan, Data's restatement and Services' answers at d148f26. The Investigator's corrections are taken as fact. Also read: cis-internal.openapi.yaml (`/payments:batch`), account-api.openapi.yaml (`RejectDecision`, `Money`), NIS-6 V1 DDL on origin/NIS-6-db-schema (`outbox.id uuid PRIMARY KEY`, "id is the CloudEvents id"), NIS-18's description.

## My read

The plan closes the big class-4 hole: addresses and a phone no longer go into Kafka, its DLTs or its logs. Its answer, though, opens a new class-2 surface. Two things here cannot be undone: a published event (it stays in Kafka for the retention period, and we cannot recall it), and the rule for event ids once consumers have recorded ids in `processed_event`. Rigour goes there. Elsewhere the plan is fine at speed.

## Never-exempt findings (to John: fix in this card, or card at high)

**F1. Class 2: the new `GET /internal/service-requests/{requestId}` returns any account's addresses and phone, and request ids are sequential.** The steps:
- `SR-#####` comes from a sequence that starts at 10482 (NIS-6 DDL), so ids are trivial to enumerate.
- An implementer marks `/internal/**` as `permitAll` ("it's only internal"), or the existing customer JWT chain accepts any realm token. Then any customer token, or no token at all through a gateway route with a wildcard prefix, reads every customer's move details.
- Per the Investigator, no card builds the endpoint (NIS-14), the caller (NIS-17), the `account-internal` client and role (NIS-21), or keeps it off the gateway (NIS-27).

Fix in this card, about 10 contract lines plus AC lines on four cards:
- The yaml states that a customer token, an `ops-admin` token and a `cis.internal` token without `account.internal` each get 403, and that a wrong audience gets 401.
- NIS-14 gets an AC: those four tests, each guard proven by deletion.
- NIS-21 gets an AC: the client-credentials client and the role. NIS-27 and NIS-21's gateway get an AC: `/internal/**` is never routed.
- Separately, the plan must extend the redocly role enum. Otherwise the lint fails (Investigator #7).

**F2. Class 4: `rejected.v1.reasonText` is free text written by a clerk (up to 500 characters, NIS-4 `RejectDecision`) and published in an event.** The steps: a clerk writes "We don't serve 118 Lakeview Drive", and that address is now in `service-request-results`, its DLT and any log of the record. The plan bans "free-text notes" in events but keeps this one. Options:
- (a) The CIS fills `reasonText` from a canned text per `reasonCode`, held in contracts-java; the clerk picks only the code. This is the only mechanical close: about 20 lines in NIS-17, and the OpenAPI shape does not change.
- (b) Keep the free text, with a written exception that John signs and a hint in the clerk UI.
- (c) Drop it from the event and have the Account Service look it up: a second internal surface. Too heavy.

I recommend (a).

## Changes to the plan, ranked (at most three)

1. **Give the deterministic event ids one home, a test vector and a conflict rule.**
   - contracts-java holds the namespace UUID and the exact name string (for example `type + ":" + paymentId`).
   - A test pins one known output.
   - events.md states the rule: "a producer that hits an existing outbox `id` treats the event as already written (`ON CONFLICT (id) DO NOTHING`); never a fresh id."
   - Why: with `outbox.id` as the PK, the resume path in NIS-19 (same-run DUPLICATEs) meets a PK violation. The obvious "fix" is `UUID.randomUUID()`, and that brings back the duplicate "payment received" email Data warned about. Or the transaction keeps failing and the run stays RUNNING with no outcome.
   - The derivation is irreversible once ids are stored in `processed_event`. That is why it is pinned now.
2. **Make the class-4 guard an allowlist, not a pattern match.**
   - The test pins the exact property names of each event's `data` and of the envelope. The envelope also gets `additionalProperties: false`, so no extension attribute such as `customeremail` can ride in.
   - Prove it by deletion: add `address` to one schema and the test fails.
   - Why: the pattern match hits `notifyEmail` and `fileName` (Investigator), so someone writes exceptions into it and it decays. An allowlist is the same size and also catches names we did not think of.
3. **Lookup failure is not a poison message.**
   - events.md says the CIS consumer retries a failed or 5xx lookup with backoff and does not count those attempts toward the 3 that lead to `.dlt`. Only a schema-invalid record or a 404 goes to the DLT.
   - Why: the thin event adds a synchronous dependency on the CIS. With 3 quick retries, an Account Service restart during the demo dead-letters the move, and the request sits at SENT_TO_BILLING with no outcome. Cost: two sentences.

Also, one character: `payment.posted.v1.amount` should use `^\d+\.\d{2}$` (no minus sign), to match `cis.payment.amount > 0` (Investigator, "Money").

## Ceremony to cut

- **Do not spend a gated NIS-4 contract card on `original.postedAt`.** The fallback (original.postedOn at the run's start time) changes nothing but a display timestamp on one resent payment. The deterministic id already ensures it is applied once. Nothing about it is irreversible or never-exempt.
- **A schema registry and encryption stay out**, as the plan says.

## Slope

Flat: one card, mostly declarative. The one new mechanism (the internal endpoint) replaces the addresses in the stream, which is the right trade, but it must be guarded where it is born (F1).

## What would change my mind

- **F1:** a ratified rule that internal endpoints are never exposed by the gateway, and Account Service security that denies any path not listed. Then F1 shrinks to the four tests.
- **F2:** if John rules that clerk text shown back to the same customer is outside class 4, it becomes (b).
