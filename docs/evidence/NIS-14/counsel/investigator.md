# NIS-14 counsel: Investigator

Plan: card at 83e159a. Checked against the worktree wt/NIS-14 (c3aa0a8), origin/main (7d71dc4 at the time of writing) and the board. Verdicts: CONFIRMED, STALE, WRONG, UNCHECKABLE.

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | NIS-19 (PR #17) is open, waiting on John's CodeQL decision | STALE | CodeQL #9 was dismissed on John's word (9db7907). PR #17 MERGED 2026-12-06T01:44Z as f2572bc (`gh pr view 17`). Board commit 7d71dc4: "NIS-14 is now the second to merge, so its PR switches payment-processor to services/outbox". The worktree (c3aa0a8) does not have f2572bc (46 files; docker-compose.yml +21) |
| 2 | NIS-19's relay has no payment logic; marks published only after the broker ack | CONFIRMED | OutboxRelay.java (76 lines, the same file on f2572bc and 4597721): 100 rows per batch `FOR UPDATE SKIP LOCKED`, one transaction per batch, `send().get(timeout)` and then `UPDATE published_at`. A failed send rolls back the whole batch's `published_at`, so rows already sent go again. A hook in that transaction rolls back with them |
| 3 | Lifting the relay moves the reviewed mechanism | Partly | The quiet `ProducerListener` (NIS-19 F7: Spring Kafka's default logs the key, an account id, and the payload) is a bean in ProcessorConfig, not in OutboxRelay. Lifting the class alone does not carry it. The relay's SQL names `outbox` without a schema, so it depends on the role's search_path (local/postgres/bootstrap.sql:32-34). NIS-34 (Azure Postgres roles) does not mention search_path (grep). RelayAndLogsTest imports `com.demoutility.payments.outbox.OutboxRelay` |
| 4 | SecurityConfig: the decoder accepts [account-api, account-internal]; /api/** needs customer and an account; deny-all last | CONFIRMED | SecurityConfig.java |
| 5 | /me needs role customer or ops-admin, and a service token is 403 | Differs from contract | yaml /me: `x-required-role: any`, "needs no role and no account claim". Responses are 200, 401 and 429; no 403 is listed. The info block says "A service token gets 403 on every operation here". The plan narrows "no role" to a role |
| 6 | /me roles normalised from `realm_access.roles` or `roles` | CONFIRMED (contract); conflicts with an inherited rule | The yaml /me says exactly this. AudienceAndRole's javadoc says: "Roles are read from ONE claim path per environment (JWT_ROLE_CLAIM) ... never from several, so a user-editable claim in a second place can never grant a role." |
| 7 | No request-list endpoint | CONFIRMED | account-api.md: "There is no request-list endpoint" |
| 8 | Architecture §3.1 says the key is the request id | CONFIRMED | architecture.md:53. events.md and topics.json both say the account id |
| 9 | SR-10311's correlation_id breaks `^[0-9a-f]{32}$` | CONFIRMED | R__seed.sql has `corr-2b81d0e4-5c1a`; the yaml has `ServiceRequest.correlationId` pattern |
| 10 | SR-10311 gets "the details form" | Incomplete | Its START payload has no `meterAccess`, which `NewStartRequest` (the START details form) requires. NIS-37 (Data, open) has the same fix as AC #2 ("seed payload filled in"), and also edits R__seed.sql |
| 11 | The account seed is not loaded today | CONFIRMED | application.yml `locations: classpath:db/migration` only. Compose account-service has no SEED; mock-cis has `SEED: ${SEED:-true}`. db-schema-tests SeedTest (Data) asserts on this seed: three feed items, no open request, re-applying changes nothing |
| 12 | contracts-java's `RequestStatus` enum | WRONG | Enums.java has RequestType, FinalReading, Delivery, ConfirmedBy, PaymentMethod and RejectReasonCode. There is no RequestStatus. The status set lives in the yaml, in three DB CHECKs (service_request, service_request_step, activity) and in OpenRequests' string |
| 13 | RejectReasonCode canned text; the event's id is the outbox row id; requireAccountMatch; Topics and `.dlt` | CONFIRMED | Enums, ServiceRequestRejected (the reader rebuilds the text from the code), EventIds (no `requested` method; events.md: "`requested` uses its outbox row's id"), EventGuards, Topics |
| 14 | correlationId also goes in the event's `traceparent` | Needs more than the id | The envelope requires `traceparent` with pattern `^00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$`: a span id and flags as well as the trace id |
| 15 | Canonical comparison, "defaults NOT applied" | Fact for the design | The event requires `notifyEmail` (a boolean), and NotifyEmail defaults to true in the yaml, so the event must apply the default. The portal always sends `notifyEmail` (model.ts:163-177) |
| 16 | A 503 when the CIS is down at submit | Not in contract | POST /service-requests lists 202, 400, 401, 403, 409, 422 and 429. NIS-15 serves the same 503 elsewhere (ProblemAdvice: "noted for NIS-41"). NIS-41's card does not mention 503 (grep) |
| 17 | Unknown and foreign serviceAddressId give one 422 through `ServiceAddresses.owned()` | CONFIRMED | owned() returns empty for both |
| 18 | Not serviceable gives a 422 on /start/address | Fact for the design | The CIS check answers 200 `serviceable:false`. Its 422 pointers are relative to AddressCheckRequest (`/address/...`). CisClient.checkAddress returns `Relayed(status, body)`. The account-service README calls the CIS "the one home of the address rules" |
| 19 | Dates must be after today in `DEMO_ZONE` (America/New_York) | No source names a zone | The contract says only "must be in the future" (in a 422 example). The portal compares against the customer's local today (model.ts:105). America/New_York is held by display.ts, database.md (postedOn) and payment-file.md. `DEMO_ZONE` is a new name |
| 20 | Idempotency: UNIQUE (account_id, idempotency_key); activity has one row per object; limit 1-50, default 20; processed_event PK | CONFIRMED | V1__account_schema.sql; the yaml `limit` parameter. event_id is a `uuid` column |
| 21 | No schema change; V1 holds every table | CONFIRMED | V1. NIS-37 (open) plans a V2 on the same schema (activity PAYMENT `file_name`, reject_reason_code CHECK) |
| 22 | Kafka in account-service | Not yet present | account-service/pom.xml has no spring-kafka and no Testcontainers Kafka. The compose account-service block has no KAFKA_BOOTSTRAP_SERVERS and no kafka depends_on |
| 23 | "Consumers wait for topics on a fresh stack" | UNCHECKABLE here | Compose creates no topics and does not set auto-create. NIS-25 (Platform, open) records that `payments` auto-creates locally with 1 partition, not 3. What a consumer does on a missing topic needs a drive |
| 24 | NIS-17's lookup waits on NIS-14 | Board differs | NIS-17's dependencies are NIS-4, NIS-5 and NIS-6. Its note: "proven by test only until NIS-14 merges". NIS-23 does depend on NIS-14 |
| 25 | PrivacyAllowlistTest guards the event | Scope | It checks the schemas' property paths against an allowlist, not the event account-service builds |
| 26 | A matcher is proven on a path with no endpoint (403 vs 404) | CONFIRMED | knowledge-base.md:239 |
| 27 | Re-plan at about 2,000 lines | CONFIRMED | 2x the top of the L band; CLAUDE.md gate |

## What the plan leaves out (facts, not advice)

- **Docs that disagree with the thin event.** database.md "Customer data" still says addresses and phones appear in "the request event payloads", which ADR-008 and events.md overrule. account-api.md lists only account-api and cis-internal as source files; account-internal.openapi.yaml is not mentioned there.
- **Holders and deciders outside this card:** NIS-37 (seed SR-10311 meterAccess, activity `file_name`, reject-code CHECK); NIS-22 (traceparent, OTel); NIS-25 (topic creation, auto-create off); NIS-41 (contract wording, where NIS-15 parked the 503); NIS-17 (lookup retry, 404 to the DLT); display.ts (the America/New_York display zone); the CIS (address rules).
- **Inherited rules the plan's text does not cite:** one role-claim path (AudienceAndRole); the quiet producer listener (NIS-19 F7); a foreign or malformed id is 404; the seed switch (database.md "Migrations and seed"); never log payloads (database.md).
- **Forest tool:** not adopted in this project.
- **Files several open cards touch:**
  - docker-compose.yml: NIS-14, NIS-33 (In Progress), NIS-48, NIS-25;
  - account R__seed.sql: NIS-14 and NIS-37;
  - services/payment-processor: NIS-14 (the relay switch) and NIS-48 (README lines).
