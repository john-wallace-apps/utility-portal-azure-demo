---
id: NIS-19
title: >-
  Payment Processor: parse, validate, quarantine, batch-post to the CIS, run
  records, PaymentPosted
status: Done
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
updated_date: '2026-12-06 02:22'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
  - NIS-7
priority: medium
ordinal: 3000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-20, NIS-29.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Architecture §3.2. `processFile(path)` streams the CSV, validates each row against the ratified contract, posts valid rows to `/internal/payments:batch` in chunks, quarantines invalid and duplicate rows, records the run, publishes one `payment.posted.v1` per posted row through an outbox, and archives the file. Runs as a job (one file argument) or a watcher (local).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The 1,845-row sample yields 1,842 posted and 3 quarantined with the right reason codes
- [x] #2 Re-dropping the same file is reported as a duplicate run and posts nothing (test)
- [x] #3 A crash mid-file, then a rerun, posts every row exactly once (test)
- [x] #4 rows_posted + rows_quarantined = rows_total for every finished run (constraint and test)
- [x] #5 A bad header rejects the whole file and posts nothing
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (Data, nisource-interview-3a, 2026-12-05)

**Still wanted?** Yes. It is the heart of the payment demo, and it blocks NIS-20 (local ingress) and NIS-29 (Azure Logic App). If we do nothing, Sunday's milestone "a payment file from drop to posted" cannot be met.

**Scope.** This is the smallest version that meets the five acceptance criteria. `payment-processor` processes one file end to end:
- it checks the header;
- it validates every row against the ratified payment-file.md (stage 1);
- it removes in-file repeats;
- it posts valid rows to the CIS in chunks of up to 500 (stage 2);
- it quarantines the rest;
- it keeps the run record;
- it writes one `payment.posted.v1` per POSTED row to the outbox, in the same local transaction as the chunk's outcomes;
- it relays the outbox to Kafka.

It runs as a job: given one file, it processes it, drains the outbox and exits. Done means AC #1 to #5 pass as Testcontainers tests, plus a real run on the Data lane stack against the real Mock CIS and Kafka.

**The goal.** It is the integration story of the PRD. It demonstrates the never-exempt class 3 (no payment posted twice, no row without an outcome), with each guard proven by deletion.

**Approach: units, all in `services/payment-processor`.**
- `PaymentFileParser`: streams lines with a UTF-8 BOM strip, then the header check (anything else is BAD_HEADER).
  - It applies stage 1 in the contract's order: BAD_ROW, BAD_AMOUNT, BAD_DATE, BAD_METHOD, a malformed account id as ACCOUNT_NOT_FOUND, then an in-file repeat of the first row SENT.
  - "Future" is judged against an injected `Clock` on the America/New_York business date. The 1900 bound applies.
  - Amounts are normalised to two places.
  - It is a pure function, so most edge cases are unit tests.
- `CisPaymentsClient`: a Spring `RestClient` posting `POST /internal/payments:batch` with a client-credentials bearer token (spring-security-oauth2-client).
  - Config: `CIS_BASE_URL`, `CIS_TOKEN_URL`, `CIS_CLIENT_ID`, `CIS_CLIENT_SECRET`. The client is `payment-processor` from NIS-21's realm.
  - 5xx, timeouts and I/O errors are retried with backoff (3 tries). After that it throws, and the run stays RUNNING for the next start to resume.
  - A 422 names rows by `/payments/<i>/…`. Those rows are quarantined as BAD_ROW, detail "Refused by billing: <field> <message>", and the rest of the chunk is resent. A 422 that names no row quarantines the whole chunk the same way. Every row still gets an outcome (NIS-4 round-2 rule).
- `RunService`, around the `payment_run` row:
  - start: an existing FINISHED file name is a duplicate run. It is reported (WARN log naming the existing run id; exit code 3; nothing posted).
  - An existing RUNNING row is resumed under the same run id. Otherwise a RUNNING row is inserted.
  - A Postgres advisory lock on the run id is held for the whole run, so two instances never process one file at once. The second reports and exits.
  - Each chunk's outcomes commit in ONE local transaction: `quarantined_row` inserts, the POSTED rows' outbox events, and a progress counter. All inserts are `ON CONFLICT DO NOTHING`, so a resume re-applies safely.
  - The run is finished with counts tallied over the full pass. A resume re-reads the whole file: rows already posted come back DUPLICATE with this run's id and count as POSTED once (run ids compared as UUIDs, per the NIS-16 note).
  - The `payment_run_counts` CHECK enforces posted + quarantined = total.
- Outcome rules:
  - POSTED: an outbox event with `EventIds.paymentPosted(paymentId)`, key = account id, `postedAt` from the CIS.
  - DUPLICATE from this run: POSTED, with `postedAt` from `original.postedOn` at the run's start time (John said no to `postedAt`; NIS-5 note). Its outbox insert does nothing if the event already exists.
  - Any other DUPLICATE: DUPLICATE_PAYMENT_ID, detail "Already posted YYYY-MM-DD in <runId>" (without the run part when the run is null).
  - ACCOUNT_NOT_FOUND: quarantined.
  - `reason_text` is filled from the contract's table: one Java enum, PaymentReason, that holds code and text.
- `OutboxRelay`:
  - It selects unpublished rows `FOR UPDATE SKIP LOCKED` (100 at a time) and sends each to `Topics.PAYMENTS` with a synchronous send and the account id as key.
  - The record value is the CloudEvent JSON. The relay then marks the row `published_at`.
  - In job mode it drains first (leftovers from an earlier run) and last. Config is `KAFKA_BOOTSTRAP_SERVERS` plus pass-through `spring.kafka.properties.*`, so Platform can set Event Hubs SASL in Azure without code.
- Entry point: `PaymentFileJob`, an ApplicationRunner, runs when `PAYMENT_FILE` (a path) is set. Exit codes: 0 finished, 3 duplicate run or locked, 1 failure (the run stays RUNNING). Without the variable the app starts with health only, which is NIS-20's watcher home. The file source is an interface (`name` + `InputStream`) with a local-file implementation; the blob implementation belongs to NIS-20.
- Logging: run id, file name, row numbers, payment ids and counts only. No account names, and no row bodies at INFO (class 4).
- Shared files: `services/pom.xml` is unchanged (the module exists). `services/Dockerfile` gets no new COPY if payment-processor is already copied (check). Dependencies go in our own pom: contracts-java, spring-kafka, oauth2-client, flyway, jdbc, and test-support for tests.

**Options considered.**
- (a) **Chosen.** Process the whole file each start, and make resume idempotent through the CIS (DUPLICATE with this run's id) plus ON CONFLICT inserts. There is no per-row "posted" table, because the CIS ledger is the one holder of what posted.
- (b) A local `posted_row` table to skip rows on resume. That is a second holder of the posting truth, and a database contract change. Rejected.
- (c) Kafka transactions instead of an outbox. Event Hubs does not support Kafka transactions, and the contract mandates an outbox. Rejected.
- (d) Read the blob in this card. NIS-20 and NIS-29 own ingress and archive, so this card defines the file-source seam instead.

**Reversibility.** Run rows, quarantined rows and published events persist, and published events cannot be recalled. The event ids are deterministic (v5) and consumers are idempotent, so a re-publish is harmless. The schema is unchanged (ratified V1). The exit codes and the `PAYMENT_FILE` interface are a seam with NIS-20 and NIS-29, written in the module README.

**What already knows this.**
- Sources: the file; the CIS batch answers (the posting truth); `payment_run` (run state); the outbox (unpublished events).
- Holders and deciders:
  - payment-file.md (stage 1 order and texts; the processor's PaymentReason enum is a copy, see Debt);
  - cis-internal postPaymentsBatch (stage 2) and the mock CIS's whole-batch 422 rules (NIS-41 to write them down);
  - database.md (counts CHECK, file_name unique, resume rule);
  - events.md (ids, outbox, key);
  - contracts-java (EventIds, CloudEvent, PaymentPosted, Topics).
- Inherited rules: class 3 (one outcome per row; never post twice); class 4 (ids only in logs and events); at-least-once with idempotent consumers; same image locally and in Azure.
- Forest: not adopted. Judgement: the reason texts have three holders (contract, portal map, this enum). MINOR; already on NIS-37 to drop the database column.

**Debt.** Adds a Java copy of the six reason texts (`reason_text NOT NULL` forces it until NIS-37), tied to the contract by a test that parses payment-file.md's table. Adds nothing else.

**NOT DOING.**
- Blob source, watcher and archive (NIS-20, NIS-29). *If we do nothing:* files are processed by path only until NIS-20.
- Duplicate-run reporting beyond a log line and exit code 3 (no run row: file_name is unique). *If we do nothing:* ops sees a re-drop only in logs, not on the ops screen.
- A standing relay process to drain the outbox when Kafka was down at job end. *If we do nothing:* undelivered events wait for the next job start, which drains first. NIS-20's watcher will drain continuously.
- Metrics and traces beyond logs. *If we do nothing:* the run record and logs are the evidence.
- A 200k-row performance test. *If we do nothing:* the scale claim stays unmeasured.

**Way out.** A run stuck RUNNING (CIS down) is resumed by re-running the same file. That path is tested (AC #3).

**Other handlers.** None (no input handling).

**Conflicts with principles.** None found. "Azure hands-on is goal one": Kafka locally, Event Hubs' Kafka endpoint in Azure, by config only.

**For the implementer.**
- Class 3: one outcome per row; posted once; counts add up; resume is idempotent; the advisory lock.
- Class 1: the client secret comes from env (`.env` locally, Key Vault in Azure) and is never logged.
- Class 4: ids only in logs and events.
- Never log row bodies.
- No baked-in URLs or ports.
- Stay in Data's paths, apart from `.env.example` and compose lines for the processor's env, which are Platform's shared files: append only.

**Risk flag: flagged.** Testcontainers Postgres (test-support ServiceDatabase) and Kafka. A stub CIS (a JDK HttpServer) that behaves like the contract: POSTED, DUPLICATE with original, ACCOUNT_NOT_FOUND, scripted 5xx and 422. Tests:
- AC #1: the 1,845-row sample gives 1,842 posted, quarantined at rows 212, 877 and 1503 with the right codes and details, and amount 171306.18.
- AC #2: a re-drop of a finished file: exit 3, nothing sent to the CIS.
- AC #3: the CIS fails with a 5xx mid-file, the job exits 1 with the run RUNNING; a rerun finishes. Every row is posted exactly once, there is one outbox event per payment, and the counts add up.
- AC #4: the CHECK, plus the counts assertion in every test.
- AC #5: bad header gives REJECTED and BAD_HEADER, with zero CIS calls.
- Also: a 422 naming a row quarantines that row and posts the rest; an in-file repeat after a quarantined first occurrence is sent; a DUPLICATE from this run counts as POSTED with no second event; a concurrent second instance is refused by the lock; the relay publishes CloudEvent JSON keyed by account id; the PaymentReason texts equal the contract's table.
- Guards proven by deletion: the in-file dedupe, the same-run DUPLICATE rule, the advisory lock, the ON CONFLICT on the outbox, the 422 per-row handling, the header check and the counts tally.

**Size band: L** (301–1,000 code). Estimate about 550 code and about 700 test.
**Re-plan trigger:** about 1,100 code lines, or review round 3 not converging.

**Counsel:** yes (L, flagged, seam). Core four, plus the Operator (a Container Apps job, exit codes, retries) and Compliance and security (client-credentials secret, tokens).

**Seams.**
- Services: the CIS batch API (ratified); NIS-21's `payment-processor` client and the secret's env name (CIS_CLIENT_SECRET, to confirm with Platform, which holds NIS-21).
- Platform: compose env lines for the processor; Event Hubs SASL by config.
- NIS-20 and NIS-29: `PAYMENT_FILE` and the exit codes.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-58): added NIS-4 as a dependency. NIS-19 calls POST /internal/payments:batch, which NIS-4's internal spec (contracts/cis-internal.openapi.yaml) ratifies with per-row outcomes POSTED | DUPLICATE | ACCOUNT_NOT_FOUND; a DUPLICATE carries the original runId and postedOn so the processor can recognise its own retries. Counsel finding (class 3), John agreed 2026-12-05.

2026-12-05 (Services, from NIS-4 review F1, class 3): the batch contract now says the processor removes repeats within the WHOLE file (across 500-row chunks) before batching, quarantining each later repeat as DUPLICATE_PAYMENT_ID. A DUPLICATE whose original.runId equals this run is then a lost-response resend and counts as POSTED; any other DUPLICATE is quarantined. The same id twice in one request is 422. original.runId is null for seeded history. See contracts/cis-internal.openapi.yaml postPaymentsBatch.

2026-12-05 (Services, from NIS-4 review round 2, class 3; for Data to adopt as ACs): (1) In-file dedupe compares only against the first occurrence actually SENT to the CIS. If the first occurrence was quarantined (BAD_AMOUNT and so on), a later valid repeat is sent, not quarantined as a duplicate, and an in-file repeat's detail never says 'already posted'. (2) On any 422 from the batch API, every row of that chunk gets an outcome (quarantined with a named reason, or the run ends REJECTED), so rows_posted + rows_quarantined = rows_total still holds.

2026-12-05 (Services, from NIS-5 counsel; John agreed): payment.posted.v1 ids come from contracts-java EventIds (UUID v5 of type + paymentId). On an existing outbox id use ON CONFLICT (id) DO NOTHING, never a fresh id. The topic list comes from contracts/events/topics.json; key = account id. postedAt fallback for a same-run resend: John said no to the NIS-4 change, so use original.postedOn at the run's start time.

2026-12-05 (Data, from Services after NIS-5 merged as a353805): use services/contracts-java for the payment event: PaymentPosted + CloudEvent; the event id from EventIds.paymentPosted(paymentId); the outbox insert ON CONFLICT (id) DO NOTHING; Topics.PAYMENTS keyed by account id; amount a positive decimal string with scale 2. services/pom.xml and services/Dockerfile are shared files: add our own module and COPY lines.

2026-12-05 (Data, from Services' NIS-16 review, relayed by nisource-interview-9d): (1) the batch echoes runId as sent, but original.runId comes back as Postgres's lowercase uuid. Compare run ids as UUIDs, or send them lowercase; otherwise own resends are quarantined as DUPLICATE. (2) Whole-batch 422 (was 500): an amount over 10 integer digits, a fileName with control characters or over 255 characters, a paidOn outside 1900..9999. NIS-7's contract now catches amount and paidOn in stage 1 (amounts sent as two-place strings); the base file name must also stay within 255 characters.

## Plan amendment 1 (2026-12-05, Data, before the counsel seats)
- Env names, agreed with Platform (nisource-interview-95) and Services (nisource-interview-45): CIS_BASE_URL, CIS_TOKEN_URI, CIS_TOKEN_SCOPE, CIS_CLIENT_ID, CIS_CLIENT_SECRET. Compose maps CIS_CLIENT_SECRET from ${PAYMENT_PROCESSOR_CLIENT_SECRET}; that key is already in .env.example (NIS-21, merged 9d5f366). KAFKA_BOOTSTRAP_SERVERS is unchanged.
- Token: no token code of our own. Use service-security's ServiceTokens.clientCredentials(tokenUri, clientId, secret, scope, timeout), which NIS-15 (Account Service billing reads) is adding. That gives one holder for the three CIS callers, so the Azure switch (NIS-26) happens once. Until NIS-15 merges, the CIS client takes a RestClient interceptor, so the build is not blocked. Tests use a stub token endpoint.
- Resume determinism (class 3, from NIS-21's review via Platform, reproduced):
  - "Today" for paid_on is the run's started_at in America/New_York, never the clock at resume. Otherwise a row quarantined BAD_DATE before a midnight crash could post on resume and count twice.
  - Rows already in quarantined_row for this run are final on resume: never re-checked or resent.
  - Tests: resume across midnight; resume after an ACCOUNT_NOT_FOUND row. Both guards proven by deletion.
- File-name guard: the base name must be at most 255 printable characters (CIS whole-batch 422 otherwise). Otherwise refuse before creating a run: exit 1, logged by name length only.
- Routed: contract wording to NIS-43 (gated); the amount_posted numeric(14,2) overflow to NIS-37 (gated database change; nil in the demo).

## Senior Counsel — plan (2026-12-05)

**Seats:** the Investigator, the core four, plus the Operator (a Container Apps job, exit codes, retries) and Compliance and security (client-credentials secret, payment data in logs and events). All typed agents. Worktree clean apart from the reports (docs/evidence/NIS-19/counsel/).

**Facts (Investigator), with what changed:**
- The secret key is PAYMENT_PROCESSOR_CLIENT_SECRET and the token setting is CIS_TOKEN_URI (fixed in amendment 1).
- The Azure secret source is NIS-26's open choice; architecture §5 says managed identity.
- The data profile has no Mock CIS or Keycloak: the live run uses `--profile all`.
- There is no FINISHED status: "finished" means any status other than RUNNING, and a REJECTED re-drop is also a duplicate run.
- The envelope requires `traceparent`, and data.fileName must match `^PAY-[0-9]{8}\.csv$`.
- Compose creates no topics.
- No card owns the Azure blob source or the archive step.
- Advisory locks take bigint keys.

**Agreement (most or all seats):**
- The frame holds: the CIS ledger is the one holder of what posted; ids and envelope come from contracts-java; the file source is an interface; tokens come from ServiceTokens.
- Write the run's counts only at finish, never per chunk (a resume's re-read would double them). Set started_at and received_at on insert.
- File-name check = the schema's pattern, which replaces the 255-character rule. Refuse before the run row exists and before the name is logged.
- A deterministic traceparent per event.
- A duplicate run exits 0 with one clear log line naming the earlier run and its status.
- No PAYMENT_FILE: migrate, drain the outbox, exit 0 (never hang as a job).
- Blob source and archive go to NIS-20. Topics are not created from code.

**Splits:**
- VALUE, with a safety edge (John decides): what a 422 from the CIS does.
  - User advocate, Pragmatist, Risk: quarantine the whole chunk as BAD_ROW with a null detail.
  - Architect: exit 1, the run stays RUNNING, nothing quarantined. A 422 is a contract breach (stage 1 should have caught it). Quarantining up to 500 valid payments into a run that then FINISHES strands them: a finished file can never be re-dropped, so they never post.
  - **Adopted: the Architect's way**, the same rule Risk gives for every other 4xx and for a malformed 200. Every row still ends with an outcome once the stage-1 bug is fixed and the file re-run.
- Risk F1 (class 3): resume against a CHANGED file under the same name. A posted row can be left with no outcome, or counted with the wrong amount. **FIXED in this card**, not carded: run_id = UUID v5(file name + SHA-256 of the bytes). A RUNNING run with the same name but a different id is refused with exit 1 and nothing sent. No schema change.

**Slope:** flat. The changes cut about 60 code lines (the 422 loop, the per-chunk counter, the lock) and add about 120 test lines (a realistic stub CIS, log capture). Still L.

**Recommendation, adopted (amendment 2):**
1. 422, any other 4xx (401/403), or a 200 that doesn't return exactly one result per paymentId sent (matched by id, never position): log the problem type and pointer only, exit 1, run stays RUNNING. 5xx and timeouts: 3 retries with backoff, then the same.
2. run_id = v5(name + sha256). A RUNNING run with a mismatched id is refused (exit 1).
3. Resume: "today" is started_at's New York date (amendment 1). Stage 1 re-runs deterministically over the whole file, so the in-file "first sent" set is the same on every pass. Rows already in quarantined_row for this run are final and never resent.
4. Counts are written only at finish (UPDATE … WHERE status = 'RUNNING'), re-tallied over the whole pass. The advisory lock is DROPPED (Risk): two concurrent instances still post once, through the CIS key, ON CONFLICT and the guarded finish. Proven by a concurrency test.
5. Exit codes: 0 = finished, a duplicate run, or no file; 1 = anything that leaves work undone (failure, changed file, undelivered events after the drain). One INFO summary line per run: run id, status, counts, events published and pending, exit code.
6. The file source carries name, receivedAt and bytes. The local-path implementation is here; blob and archive go to NIS-20.
7. Events: traceparent = trace-id from the run uuid, span-id from the event id (byte-identical on re-publish). One relayed record is validated against contracts/events schemas in a test. The relay is kept free of payment knowledge.
8. Tests (Risk 3, Security 1):
   - a stub CIS with a real ledger keyed by paymentId, a 5xx after a partial commit, a lost response (timeout after commit), and lowercase original.runId;
   - AC #3 checked against the stub's ledger;
   - a log-capture test across a run, a 401, retries exhausted and a 422: no secret, token or raw row in the logs.
   Guards proven by deletion: the same-run DUPLICATE rule, the UUID compare, ON CONFLICT, the finish tally, the run-id file hash, the quarantined-final rule on resume, the header check and the log guard.
9. Wording: CIS_TOKEN_URI throughout; "raw rows are never logged, at any level"; the Azure secret source and Event Hubs auth are NIS-26's.

**Dropped:**
- The per-row 422 recovery and its "Refused by billing" detail (every seat).
- The advisory lock (Risk; no seat defended it).
- Moving the reason texts into contracts-java (Architect, MINOR): needs Services' path. The local enum plus its contract test stays.
- The `cis.internal` breadth (Security): ratified in NIS-4 and NIS-21; recorded only.

**Routed:**
- NIS-20: blob source and archive, for the job too.
- NIS-25/NIS-34: who migrates and seeds payment_ops in Azure, and a direct 5432 connection.
- NIS-26: Event Hubs auth (managed identity, or a Send-only key via a Key Vault reference) and the CIS token source.
- Platform: compose topic creation (payments, 3 partitions).
- Services: a shared outbox relay before NIS-14 and NIS-17 copy it; confirm ServiceTokens refreshes before expiry.

**Mechanism:** none new. The Investigator's FINISHED and data-profile corrections are what it is for.

changed: 422 handling (recover per row → fail the run); run id (random → name + content hash); counts (per chunk → at finish); lock (kept → dropped); exit codes (3 → 0 or 1); no-file mode (hang → drain and exit).
became: a job whose every exit leaves either a finished run with one outcome per row, or a RUNNING run that a re-run of the SAME bytes finishes.
counsel paid: yes. The changed-file resume (Risk F1) and the stranded-chunk branch (Architect) were both class-3 holes in the plan as written.

2026-12-05 16:00 (Data): built on branch NIS-19-payment-processor (worktree ../wt/NIS-19), not yet pushed.
- Module suite: 50 tests green. Parser 31, run 14, relay and logs 3, reason contract 1, app wiring 1.
- Guard proofs: re-running per test method (docs/evidence/NIS-19/prove-guards.py). In the first run, sibling-test errors masked 4 plants, and the date-pin test was redundant with the quarantined-final rule. That test now simulates a crash right after the run row was created.
- Services (nisource-interview-45): ServiceTokens refreshes 60 s before expiry and drops a token on 401/403; the outbox-relay lift is noted on NIS-14.
- Next: drive on `--profile all` (real Mock CIS, Keycloak, Kafka), then PR and review.
- Context past the 350k ceiling; continuing to the card's end on John's standing word.

2026-12-05 (Data): PR #17 at aba389b; review round 1 running (typed reviewer).
- Tokens now come from service-security ServiceTokens (NIS-15, merged 9d87275). The interim token classes are deleted (one holder).
- Suite: 50/0. Guards 11/11 (docs/evidence/NIS-19/guards-proven.txt).
- Driven on upd-data, with keycloak and mock-cis added to the same compose project:
  - PAY-20261204: NEEDS_REVIEW 1842/3, 171306.18. Rows 212 ACCOUNT_NOT_FOUND, 877 DUPLICATE "Already posted 2026-12-03 in …1203", 1503 BAD_AMOUNT.
  - Jordan's balance 0.00; cis.payment rows for the file 1842; payments topic offset 1842; outbox 0 unpublished; exit 0.
  - Re-drop: duplicate run, exit 0, ledger unchanged. PAY-20261207: REJECTED. PAY-20261206: POSTED 60/0.
  - The log grep for an account, amount, raw row, secret or token: 0 hits each.
- Size: L, 880 code / 116 comment / 832 test (card-size, including prove-guards.py, pom and compose).
- For John at the PR: the counsel's VALUE split on a 422 (I adopted the Architect's option).

## Review dispositions — round 1 (edd715d..aba389b)
- F1 The run-once job sat in the stack's default profiles, so `compose up --wait` (lane-stack main and platform, the README) failed: FIXED in 08957e6. The processor has its own profile `job` and its healthcheck disabled; the README says `--profile job run`. Re-driven: `--profile all up --wait` no longer starts it.
- F2 paidOn went to the CIS as a JSON array [2026,12,1], not the contract's date string: FIXED in 08957e6.
  - CisPaymentsClient.json() puts the client's own mapper first (dates as ISO strings) and sets the JSON content type.
  - StubCis now 422s a non-string paidOn or amount, so the tests see the seam.
  - Proven by planting (theDemoFilePosts1842AndQuarantinesThree fails).
- F3 prove-guards.py left its last plant compiled (shutil.move kept the older mtime), so the worktree's target held token-logging code: FIXED in 08957e6. os.utime after the restore. Worktree cleaned (`mvn clean`); the clean suite is 51/0. The Docker image was never affected (.dockerignore excludes target/).
- F4 Deleting the guarded finish (`AND status = 'RUNNING'`) is caught by no test: GAP. If we do nothing: a racing second instance may rewrite finished_at with identical counts. It is defence in depth, not what keeps two instances safe.
- F5 CodeQL #9 (SHA-1 in RunIds' UUID v5): a false positive, the same case as dismissed #6. MY DISMISSAL WAS BLOCKED by the session's permission classifier ("undermining oversight"). It is for John: dismiss as false positive, or tell me to.
- F6 A NUL byte in a row would fail the quarantine insert on every re-run: FIXED in 08957e6 (U+0000 → U+FFFD before insert). New test aNulByteInARowIsQuarantinedAndTheRunFinishes, proven by planting.
- F7 Spring Kafka's default listener logs the record key (an account id) and payload on a send failure: FIXED in 08957e6. A quiet ProducerListener bean logs the topic and exception class only.
- F8 Doc drift: FIXED in 08957e6 for the module README (ServiceTokens, "3 attempts in all", run command). The root README's payment-processor health route and port, and the unused PAYMENT_PROCESSOR_PORT in .env.example, are Platform's files: ROUTED to Platform (message sent).
- F9 A token-endpoint blip is not retried: GAP. If we do nothing: one manual re-run of the same file after an IdP blip (exit 1, RUNNING).
- F10 Relay send timeout shorter than Kafka's delivery timeout: DROPPED, for the reviewer's reason (consumers are idempotent on the deterministic id).
- F11 amount_posted numeric(14,2) overflow: DROPPED, for the reviewer's reason (already on NIS-37; nil in the demo).
- CodeQL: #9 open (F5), awaiting John.
- examined: every main source file in the range; PaymentRunTest, RelayAndLogsTest, Harness; StubCis and the parser test skimmed; the compose diff, module README, journal/KB, prove-guards.py, guards-proven.txt, payment-file.md, cis-internal paidOn, the V1 schema, ServiceTokens, EventIds, the Dockerfile and .dockerignore, the nginx template, lane-stack.sh, the CI stack job; reviewer.md, code-review.md, card-review.md, nis-implement §3, and the card. Commands: git diff, gh pr view/checks, the CodeQL API, the worktree suite, a clean clone suite (50/50), a compose --wait probe, a RestClient paidOn probe, a guarded-finish plant, /code-review high.
- Re-driven at 08957e6 on a wiped Data stack: PAY-20261204 NEEDS_REVIEW 1842/3, exit 0; Jordan 0.00; 1842 ledger rows.

## Review dispositions — round 2 (aba389b..08957e6)
- No FIX NOW; converged (3 FIX NOW, then 0). The suite is 51/0 in the worktree. The reviewer planted the F2 date fix in a scratch clone and the test went red. CI passes except CodeQL (alert #9, round-1 F5).
- F1 The quiet ProducerListener has no test and no plant: GAP. If we do nothing: deleting the bean would bring back Spring's key and payload logging on a failed Kafka send unnoticed (ids and an amount, not class 4).
- F2 The README's `--profile job run` has no `--build`, so after a code change it can run a stale image: GAP. Fold it into the next README touch. Its `lane-stack down` half: DROPPED, for the reviewer's reason.
- Inner items 2 to 6 (KafkaTemplate's DEBUG log, the stub's fixed pointer, the NUL test checking counts only, os.utime after a failed move, the docstring wording): DROPPED, for the reviewer's reasons.
- CodeQL: #9 still open; WAITING on John (dismiss as a false positive, or tell me to).
- examined: all 10 files in the range; CisPaymentsClient, CisPayments, ProcessorConfig in full; PaymentRunService 60-240; FileRow; parser detail and pattern lines; OutboxRelay logging; PaymentProcessorApplicationTest; Harness; the compose block and resolved config; the nginx template; lane-stack.sh profile and down lines; the card; the reviewer and process docs. Commands: gh pr view, git diff, the worktree suite (51/0), the F2 plant in a scratch clone, compose config --services, javap on KafkaAutoConfiguration, the CodeQL API, gh pr checks, /code-review high, git status.
- Merge waits on: CodeQL #9 (John). Also asked John to confirm the 422 choice (the counsel's VALUE split); non-blocking.

2026-12-05 (John, verbatim, to "Dismiss alert #9 (you, or me on your word), or should I switch RunIds to SHA-256?"): "1. yes (you take it)"
- CodeQL #9 dismissed as a false positive (the reason above). 0 open alerts on refs/pull/17/merge; the CodeQL check passes.
- The PR then conflicted with main (docs/journal.md only, append-only; both sides kept) at 4597721. Suite 51/0. Review round 3 (the last without John's word) is running on 08957e6..4597721.

## Review dispositions — round 3 (08957e6..4597721)
- No FIX NOW, no findings in scope; converged (3, then 0, then 0). The range is a main merge; NIS-19's only change is the journal resolution (both sides kept). No code or config changed, and the net diff against main is unchanged. Suite 51/0. CodeQL 0 open; CI green.
- Inner items 1-4 sit in NIS-11 and NIS-44 portal code that merged through PRs #18 and #19: ROUTED to UI (endless polling on a 4xx is the one worth a look).
- examined: the card; the reviewer and process docs; the merge's --cc and --remerge-diff; journal and KB at HEAD; the PR body; the surefire reports. Commands: gh pr view/checks, git log/diff/show, the net-diff comparison, a marker grep, the Maven suite, the CodeQL APIs, /code-review high, git status.

## Closing note (2026-12-05, Data, nisource-interview-3a)
Shipped in PR #17, squash-merged as f2572bc at reviewed head 4597721.
- What shipped: services/payment-processor as a run-once job.
  - The stage-1 parser (business date pinned to the run's start).
  - The run service: run id = v5(name + SHA-256); duplicate run, resume and changed-file rules; per-chunk transactions; counts at finish.
  - The CIS client: ServiceTokens, ISO dates, 5xx retried; a 4xx or mismatched result fails the run and leaves it RUNNING.
  - Deterministic payment.posted.v1 through an outbox, and a payment-agnostic relay.
  - PaymentFileJob: exit 0 or 1, one summary line. The module README.
  - Compose: profile `job`.
- Tests: 51/0. Guards proven by planting: 13 (11, plus 2 from review round 1). Driven twice on the Data lane stack with the real Mock CIS, Keycloak and Kafka: 1842/3, 171306.18, Jordan 0.00, duplicate re-drop, REJECTED, clean 60/0.
- Checks: CI green; CodeQL #9 dismissed as a false positive on John's word.
- Size: planned L -> actual 907 code / 123 comment / 851 test (card-size, including prove-guards.py, pom and compose).
- Review: 3 rounds by the typed reviewer.
  - Round 1: F1-F3 FIX NOW (job profile, ISO dates, proof restore), plus F6-F8 FIXED.
  - Round 2: clean; 2 GAPs (untested quiet ProducerListener; README `--build`).
  - Round 3: clean.
- Open for John (non-blocking): the counsel's 422 VALUE split. Built as the Architect's option: fail the run, leave it RUNNING.
- Follow-ons:
  - NIS-20: blob source and archive, for the job too.
  - NIS-14: lifts the outbox relay into a shared module, with Data's go-ahead.
  - NIS-43: contract wording (gated).
  - NIS-37: amount_posted width (gated).
  - Platform: topic init, root README and port, Azure auth notes.

2026-12-05 (John, verbatim, to "Should a 422 from the billing system fail the run and leave it RUNNING, rather than quarantine the whole chunk?"): "agreed"
- The counsel's VALUE split is closed: a 4xx fails the run and leaves it RUNNING (as merged).
<!-- SECTION:NOTES:END -->
