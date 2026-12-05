# NIS-19 (Payment Processor) counsel: Investigator's facts

Plan read at 3bbc0a8. Checked against origin/main at **3f7eed1** (fetched 2026-12-05), which is 11 commits past
the worktree's a76b82d: NIS-21 (gateway and Keycloak realm) merged as PR #14 (9d5f366). It changed
`.env.example`, `docker-compose.yml`, `docs/architecture/architecture.md` §5 and added `local/keycloak/demo-utility-realm.json`.

## Claims checked

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Sample has 1,845 rows; 1,842 post for 171306.18; rows 212, 877, 1503 quarantined | CONFIRMED | Python over `local/sample-files/PAY-20261204.csv`: 1,845 rows, sum of the others 171306.18, 1,845 distinct ids, no BOM, LF only, every amount already two places, max paid_on 2026-12-03 |
| 2 | Row 212 is ACCOUNT_NOT_FOUND | CONFIRMED, from **stage 2** | `0000-9981-02` is well-formed, so stage 1 sends it; the CIS answers ACCOUNT_NOT_FOUND (absent from seed, database.md). The account-api example has `detail: null` |
| 3 | Row 877 detail "Already posted YYYY-MM-DD in <runId>" | CONFIRMED | account-api.openapi.yaml:605 `Already posted 2026-12-03 in 00000000-0000-4000-8000-000000001203`; the run id is pinned in the mock-cis seed header, lines 13-14 |
| 4 | Stage-1 order BAD_ROW, BAD_AMOUNT, BAD_DATE, BAD_METHOD, ACCOUNT_NOT_FOUND (bad pattern), in-file repeat of a row that was SENT; America/New_York; 1900 bound; two-place amounts | CONFIRMED | payment-file.md "Stage 1" items 1-6 and the Columns table |
| 5 | Up to 500 rows per call; per-row POSTED / DUPLICATE (+original) / ACCOUNT_NOT_FOUND | CONFIRMED | cis-internal.openapi.yaml:148-163, 233; `PaymentBatch.java` `@Size(max=500)` |
| 6 | "A 422 names rows by `/payments/<i>/…`; quarantine those as BAD_ROW, detail 'Refused by billing: <field> <message>', resend the rest" | **Conflicts with three written rules** | (a) The contract: "a malformed row is 422 for the whole batch and nothing is posted" (yaml:162). It defines no per-row recovery. (b) payment-file.md `detail` table: for "every other code", detail is **null**. (c) QuarantinedRow.detail: "ids and dates only" (account-api:1200). Pointers do exist in the mock: `ProblemAdvice.pointer`, `PaymentBatchService.checkWholeBatch` (`/payments/i/amount`, `/paidOn`, `/paymentId`). Pointers that name no row also occur: `/runId`, `/fileName`, `/payments` (size), `""` (unreadable body) |
| 7 | Mock 5xx is safe to resend; the rows before it are posted | CONFIRMED | `PaymentBatchService` javadoc item 3; each row is one autocommitted INSERT |
| 8 | original.runId comes back lowercase, while the response runId echoes the run id as sent | CONFIRMED | `original()` uses `rs.getString("run_id")` (a Postgres uuid, so lowercase); `Response(batch.runId(), …)` echoes the input |
| 9 | Run states "FINISHED" / "RUNNING"; duplicate = existing FINISHED file | WORDING: no status named FINISHED | V1 CHECK: `RUNNING, POSTED, NEEDS_REVIEW, REJECTED`. "Finished" = not RUNNING (`payment_run_finished`). A REJECTED file is a duplicate run on a re-drop too (payment-file.md: the seeded REJECTED PAY-20261201 "is a duplicate run") |
| 10 | Counts CHECK `payment_run_counts`; file_name unique; REJECTED needs status_reason | CONFIRMED | V1__payment_ops_schema.sql. BAD_HEADER is `status_reason`, not a quarantined_row code (quarantined_row's CHECK holds 6 codes) |
| 11 | "Progress counter" per chunk | FACT | The only counters are `rows_posted` and `amount_posted` (NOT NULL, default 0). The ops API exposes them while RUNNING (account-api:575 shows a RUNNING run with `rowsPosted: 0`). `started_at` is nullable, but the API requires `startedAt` (NIS-37) |
| 12 | `reason_text NOT NULL` forces a Java copy "until NIS-37", which is "already on NIS-37 to drop the column" | PARTLY STALE | The NOT NULL is CONFIRMED (V1). NIS-37's note (Data, from NIS-7 counsel) says "consider… drop the column or make it nullable" and that it is gated on John's word. No decision is recorded |
| 13 | EventIds.paymentPosted, Topics.PAYMENTS="payments", CloudEvent, PaymentPosted exist in contracts-java | CONFIRMED | `EventIds.java:20`, `Topics.java:13`. The outbox has `id uuid PK`, `topic`, `key`, `payload jsonb`, `published_at`, and an index on the unpublished rows |
| 14 | Outbox is mandated; Kafka value = whole CloudEvent; key = account id | CONFIRMED | events.md "Envelope", "Delivery rules" |
| 15 | "Event Hubs does not support Kafka transactions" | UNCHECKABLE here (no web access) | ADR-002 says only that Standard supports producer/consumer APIs. My recollection of Microsoft Learn, "Transactions in Apache Kafka for Azure Event Hubs": a preview, on Premium and Dedicated only. NIS-25 provisions **Standard**. Platform could confirm |
| 16 | `services/pom.xml` already lists the module; the Dockerfile already copies its pom | CONFIRMED | `pom.xml` `<module>payment-processor</module>`; `Dockerfile` `COPY payment-processor/pom.xml`. Today the module pom has no dependencies of its own, and `application.yml` has no datasource or flyway settings |
| 17 | Secret env name `CIS_CLIENT_SECRET` (to confirm); `CIS_TOKEN_URL`, `CIS_CLIENT_ID` | **WRONG / STALE** | Main 3f7eed1: the realm client `payment-processor` takes its secret from **`PAYMENT_PROCESSOR_CLIENT_SECRET`** (`.env.example`, compose keycloak env, architecture §5 table). Its service account holds `cis.internal`, and its audience mapper adds `cis-internal`. NIS-15 names its own env `CIS_TOKEN_URI` (not `_URL`), `ACCOUNT_SERVICE_CLIENT_ID` and `ACCOUNT_SERVICE_CLIENT_SECRET` |
| 18 | "client secret … Key Vault in Azure" | DIFFERS from the architecture | Architecture §5: "in Azure a managed identity with an Entra app-role assignment". cis-internal securitySchemes says the same. Open: NIS-26 note (13:45 ET) says the choice is "managed-identity tokens behind a configurable token source, or Entra app registrations with secrets from Key Vault references", to decide "with Services (NIS-15)" |
| 19 | "A real run on the Data lane stack against the real Mock CIS and Kafka" | NOT POSSIBLE AS STATED | The `data` profile starts postgres, kafka and azurite only (compose profiles; `lane-stack.sh:9`). mock-cis and payment-processor are `[all, platform]`; keycloak is `[all, platform, services]` |
| 20 | Local Kafka topic `payments` exists with 3 partitions | NOT TRUE TODAY | Compose sets no `KAFKA_AUTO_CREATE_TOPICS_ENABLE` and creates no topics. Apache Kafka defaults auto-create to on, with 1 partition. NIS-25's note (Platform, open) is to turn auto-create OFF and create the six topics from topics.json |
| 21 | Row 117 pays the demo account 128.47 (John "1. yes", NIS-7) | CONFIRMED | Row 117 `0000-1234-56,128.47`; payment-file.md |

## What the plan leaves out (facts only)

- **Producer-schema fields with no named source.** The envelope requires a `traceparent` matching `^00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$`
  (envelope.schema.json `required`), but the plan lists traces under NOT DOING. `data.fileName` must match `^PAY-[0-9]{8}\.csv$`
  (payment.posted.v1 schema), while the mock CIS accepts any 1-255 printable characters, and the plan names no file-name check. The plan does not say where `received_at` (NOT NULL) or `started_at` come from.
- **Holders of the same concept the plan does not list.**
  - NIS-17 (Mock CIS ops read APIs, Services, open) reads `payment_run` and `quarantined_row` through the `cis_svc` grant.
  - NIS-13 (ops console, UI, open) shows them.
  - The account-api `PaymentRun` and `QuarantinedRow` examples are the shapes they expect.
  - NIS-30's note (Platform) says a database reset is needed before the live drop.
- **Card text versus plan.** The NIS-19 description says "archives the file" and "one file argument". The plan
  defers archiving and uses an env var (`PAYMENT_FILE`). NIS-20's description (local; unflagged, counsel no) covers
  the Azurite watcher and archive. NIS-29's description covers starting the job "with the blob path", using the
  Logic App's managed identity. **No card names a blob file source or the archive step in Azure.** payment-file.md
  says the trigger passes a blob path and "the processor strips it".
- **Container Apps job semantics of exit code 3.** UNCHECKABLE here. My recollection of Microsoft Learn: a non-zero
  exit fails the replica, and it is retried up to `replicaRetryLimit`. NIS-25 (Platform) holds the job definition.
- **Advisory lock (Postgres fact).** `pg_advisory_lock` takes a bigint or two int4 keys, not a uuid. A lock held
  across several transactions needs one session (connection) kept for the whole run.
- **Inherited rules and their reasons.**
  - Class 3, from card-review.md §1: the processor path is flagged.
  - Class 4: `raw` and payloads are never logged (database.md "Customer data").
  - Class 1: secrets come from `.env` or Key Vault.
  - At-least-once delivery with consumers idempotent on the event id (events.md).
  - Flyway runs as `payment_svc`, and the seed location is switched by `SEED` (database.md; the mock-cis
    `FlywaySeedConfig` pattern). The plan names neither the seed switch nor any DB env names. Mock CIS uses
    `CIS_DB_URL` and `CIS_DB_USER`; `PAYMENT_DB_PASSWORD` already exists.
  - Data lane paths exclude `docker-compose.yml` and `local/` (lanes.md:12-13, Platform).
- **Other copies seen.** The `amount_posted` values in the payment_ops seed (183412.55, 149870.30) differ from the
  account-api examples (183940.55, 149872.40) for the same seeded runs.
- **Forest tool.** Not adopted in this project. The files several open efforts touch:
  - `services/test-support/.../TestIdp.java` is modified, uncommitted, in the NIS-15 worktree.
  - `docker-compose.yml` and `.env.example` were just changed by NIS-21. The NIS-19 plan appends to both.
  - `quarantined_row` and `payment_run` are touched by NIS-19, NIS-37, NIS-17 and NIS-13.

Commands: `git show 3bbc0a8:<card>`, `git fetch; git log a76b82d..origin/main`, `git diff a76b82d origin/main`, `git show
origin/main:docker-compose.yml`, `backlog task NIS-{13,15,16,17,20,21,25,26,29,30,37,41} --plain`, a Python count over the sample file,
reads of the files cited above.
