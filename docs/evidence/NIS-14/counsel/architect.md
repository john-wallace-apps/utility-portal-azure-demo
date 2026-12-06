# NIS-14 counsel: Architect

Plan: card at 83e159a. Facts from the Investigator's report (its corrections taken as fact) plus my own reads of origin/main 7d71dc4: OutboxRelay.java, ProcessorConfig.java, topics.json, Topics.java, CloudEvent.java, account V1 schema, account application.yml, lanes.md, ADR-002/006/008, account-api.openapi.yaml.

## Read

The seams are ratified (account-api, account-internal, events) and the plan mostly builds to them. Correctly: no list endpoint, events.md over architecture.md for the key, the thin event from contracts-java, the CIS as the home of the address rules. Five things do not match a home or a contract.

1. **Seed lane (WRONG in the plan).** The plan calls `db/seed/R__seed.sql` "Services' file". lanes.md gives seed data and every service's Flyway files to **Data**, and NIS-37 (Data, open) is already making the same SR-10311 fix (plus meterAccess, which the plan misses: Investigator #10). Smallest right version: NIS-14 adds only the `SEED` location switch (its own application.yml, plus one compose line agreed with Platform). The SR-10311 correlationId and payload fixes go to NIS-37, with a note on that card. If we do nothing: two lanes edit one file for the same row, and the losing merge reverts a fix.
2. **Role claim: a second holder.** /me reading `realm_access.roles` OR `roles` breaks AudienceAndRole's one-claim-path rule ("never from several, so a user-editable claim in a second place can never grant a role"). The contract's "or" describes two environments, and `JWT_ROLE_CLAIM` already picks one per environment. Use AudienceAndRole's extraction for /me; there is no second parser. The role narrowing on /me (Investigator #5) is a small departure from "x-required-role: any". I accept it, because the info block's "a service token gets 403" cannot be met any other way without inventing a service-token detector. It goes on NIS-41's wording queue with the missing 503 (Investigator #16): the contract should list 403 for /me and 503 for POST. Both are contract text, so they ride NIS-41 (gated), not this card.
3. **No RequestStatus enum exists** (Investigator #12). The plan's "no third copy" is false as written. Either add `RequestStatus` to contracts-java (Services' path; it is the Java form of a yaml enum, not a contract change) with a test that checks it against the yaml, as Topics is checked, or keep the strings. I recommend the first: it is about 10 lines, and the new status machine is the first Java code that branches on status.
4. **Business zone: a scattered fact; do not add an env var.** America/New_York is already a constant in PaymentFileParser, PaymentRunService, mock-cis BillingRepository and PaymentBatchService, the cis V1 SQL, and portal display.ts. That is 3 or more holders and SCATTERED, so MAJOR. `DEMO_ZONE` would add a sixth holder, and a configurable one that can drift from the five constants. The zone is a business fact, not a deployment setting. Container Apps run in UTC, so an explicit zone is right; making it configurable is not. Put one `BusinessZone.ZONE` in contracts-java, use it here, and card the move of the other holders (Data and Services, told to John).
5. **Hook needs the request id.** The outbox row has no request id (V1: id, topic, key, payload), and `onPublished(topic, key, id)` gets only the account id as key. The hook must read `payload->'data'->>'requestId'`, or the relay passes the row's payload. Fix the signature in the plan. A hook that throws rolls back the batch and re-sends row 1 on every 500 ms tick. That is idempotent but floods: keep the hook one idempotent statement, and test that a failing hook leaves `published_at` null.

## Challenge the frame

The plan frames the shared thing as "the outbox relay". The concern is really **how a service talks to Kafka safely**, and it has four parts:
- the relay;
- the quiet ProducerListener (NIS-19 F7, which lives in ProcessorConfig, not in the relay: Investigator #3);
- the consumer error handler, which sends to `Topics.deadLetter(topic)`. Spring Kafka's DeadLetterPublishingRecoverer defaults to `<topic>.DLT`, uppercase, so a hand-wired copy gets the suffix wrong;
- the tolerant-reader ObjectMapper.

The plan says "NIS-17 can copy it". With mock-cis (NIS-17) and notification-worker that is 3 or more holders with a RECURRING copy: MAJOR, and its answer is to encapsulate now in the module this card already creates. Name it `services/messaging` (not `outbox`). Ship it as a Spring Boot auto-configuration, so each service gets the quiet listener and the DLT handler without copying a bean. It is also the one place for the Event Hubs auth dependency if NIS-26 chooses passwordless OAUTHBEARER. That needs a callback-handler class in the image, which is code, not config (ADR-002 "SASL from configuration" covers PLAIN only; CLAUDE.md forbids connection strings in app settings). Marginal cost: about 60-80 lines beyond the lift. I tried keeping the frame (relay only, consumers local), but the DLT suffix and the listener are exactly the parts a copy gets wrong, so the frame does not hold.

Also add the new module to lanes.md's owned paths (Platform's file, by agreement), as service-security should be.

## Azure (ADR-006)

Survives, given: Kafka settings pass through `spring.kafka.properties.*` from env, as NIS-19 did. Topics and DLT hubs come from Bicep, created from topics.json (six hubs), and nothing relies on auto-create. The relay's unqualified `outbox` depends on search_path, so NIS-34 (Azure Postgres roles) must set it per role, or the module qualifies the schema from config: route this to Platform (Investigator #3). Multiple replicas are safe through `FOR UPDATE SKIP LOCKED`.

## Smallest right version and slope

Option (a), one card, still about L (the plan's 750-900, plus about 70 for the messaging extras, minus the seed fixes). The split (b) does not fix any factoring problem; it only lengthens the cycle, so I do not argue for it. Slope: the card removes one future copy (the relay) and, with change 1 below, two more (the listener and consumer plumbing). The hand-written 422 validator stays a MINOR (yaml and code both hold the field rules). Fix it in this card by making ContractOracle the judge in a table test: bodies the yaml rejects must 422 and bodies it accepts must not. Do not swap in a runtime schema validator (it would need the yaml packaged in the image, a larger change).

## Recommendation (ranked, at most three)

1. Shared module = Kafka plumbing (relay with a hook that can find the request, quiet listener, DLT error handler on `Topics.deadLetter`, tolerant reader), as an auto-configuration; NIS-17 depends on it rather than copying it.
2. Seed row fixes move to NIS-37 (Data's lane); NIS-14 keeps only the SEED switch.
3. One home each: /me roles through AudienceAndRole; a `RequestStatus` and a `BusinessZone` in contracts-java instead of `DEMO_ZONE`; card the move of the other zone holders. Plus NIS-41 notes: /me 403, POST 503.

## What would change my mind

- NIS-17 and notification-worker turn out to need no DLT (Mock CIS sends lookup 404s to the DLT per ADR-008, so I doubt it). Then the plumbing is two holders, and the lift alone is enough.
- Data says NIS-37 will not merge before the demo seed is needed. Then NIS-14 makes the row fix with Data's written agreement, and NIS-37 drops it.
- John wants the zone configurable for the demo (for example, presenting from another time zone). Then one env var read once into the contracts-java holder, not a sixth copy.
