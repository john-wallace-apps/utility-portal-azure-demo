# NIS-37 counsel: Investigator (plan v1, 99ef969)

Checked 2026-12-06 10:12 ET against `main` (99ef969; `main` is now 1fd033e, a NIS-59 board commit only), the board (backlog 1.46.1), and PR #32 (`gh pr diff 32`).

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | `started_at` nullable; `PaymentRun.startedAt` required | CONFIRMED | V1__payment_ops_schema.sql:11 (`started_at timestamptz`); account-api.openapi.yaml:1176 lists `startedAt` as required |
| 2 | The processor sets started_at at INSERT (PaymentRunService:117) | CONFIRMED | :116-119 `INSERT ... started_at ... clock.instant()`. It is the only INSERT in main code |
| 3 | statusReason enum is `[BAD_HEADER, null]`, set when REJECTED; the code writes only BAD_HEADER | CONFIRMED | openapi:1184; PaymentRunService:98. payment-file.md:35,107 name only a bad header |
| 4 | amount 10 integer digits, so about 100 max rows overflow numeric(14,2) | CONFIRMED | payment-file.md:49 `^\d{1,10}(\.\d{1,2})?$`. 100 x 9,999,999,999.99 = 999,999,999,999.00 still fits; 101 rows overflow. payment-file.md sets no row limit |
| 5 | Nothing reads `quarantined_row.reason_text`; NIS-17's ops query selects reason_code and detail | CONFIRMED | grep finds only the writer (PaymentRunService:230-233) and ConstraintsTest:119. PR #32 PaymentRunsController (diff line 1216) selects `row_number, account_id, amount_raw, reason_code, detail`. QuarantinedRow (openapi:1189-1200) has no text |
| 6 | Copies of the row texts: payment-file.md, PaymentReason, reason_text; "the portal maps the texts" | INCOMPLETE | A 4th copy exists: apps/portal/src/format/display.ts:204-209, with its own test, quarantineReasons.test.ts. The plan's "What already knows this" leaves it out |
| 7 | PaymentReasonContractTest exists because reason_text NOT NULL needs the texts | CONFIRMED | Test javadoc line 13; it compares names and texts with payment-file.md's table |
| 8 | RejectReasonCode at openapi:815 = 4 codes | CONFIRMED | openapi:815-817. contracts-java RejectReasonCode also holds canned `customerText()` (ServiceRequestRejected.java:30-34) |
| 9 | Activity.java:33 always writes file_name | CONFIRMED | Activity.java:32-36 is the only `'PAYMENT'` writer in account-service main |
| 10 | Trace.idFrom yields 32 hex | CONFIRMED | Trace.java:17-30: the traceparent group `[0-9a-f]{32}`, or 16 random bytes as hex |
| 11 | SR-10311 seed: correlation `corr-2b81d0e4-5c1a`, no meterAccess; NIS-14 serves it | CONFIRMED | account R__seed.sql:6-11; ServiceRequestStore:168,187 serves correlation_id and the payload as-is; compose SEED defaults to true (docker-compose.yml:224,240,270,302). NewStartRequest requires meterAccess (openapi:1036-1042); MeterAccess requires `phone` only (maxLength 30) |
| 12 | NIS-17's reject requires reasonText; confirm always sets cis_order_number | CONFIRMED (PR #32, unmerged) | RejectDecision requires `[reasonCode, reasonText]` (openapi:1163). PR #32 WorkQueue: confirm sets `cis_order_number = orderNumber(requestId)` (`"CIS-8"+digits`); reject sets reason_code and reason_text. No other writer |
| 13 | NIS-17 is PR #32, unmerged | CONFIRMED | `gh pr list`: 32 OPEN; NIS-17 is In Progress |
| 14 | NIS-52, NIS-40 Done; John's "2. yes" | CONFIRMED | backlog: both Done. The quote is in the card notes, 2026-12-06 00:08 |
| 15 | Data owns migrations under every service | CONFIRMED | lanes.md:12 |
| 16 | README:68 says the watcher is in profile `all` | CONFIRMED | services/payment-processor/README.md:68. NIS-59 (PR #33) is merged |
| 17 | "any Azure database already at V1" | UNCHECKABLE | NIS-34 (Azure Postgres roles and schemas) is still in the Deploy column, not Done. Whether a live server holds V1 needs a read-only `az` query (Deploy lane) |
| 18 | Card header: "unflagged", "Counsel: no (S)" | STALE | Plan v1 re-flags the card FLAGGED and sizes it M. counsel.md:35-37 convenes counsel for every contract card and every M card. card-review.md §1 flags `services/payment-processor/**` (class 3) |
| 19 | Size M, ~60 SQL + ~20 Java lines | UNCHECKABLE | an estimate |

## What the plan leaves out (facts)

- **The CIS seed has the same gap.** The plan says the CIS payload stays unchanged. But mock-cis R__seed.sql:80-88 seeds `work_item` SR-10311 with no `meterAccess`, plus extra keys `requestId`, `accountId` and `submittedAt`. PR #32 serves `work_item.payload` as `WorkItem.details` (ServiceRequestDetails, then NewStartRequest, which requires meterAccess). `GET /ops/work-queue?status=CONFIRMED` (openapi:368-378) returns it. The plan's "the CIS never needed it" covers the event only.
- **Existing tests the new checks break.** None of these are named in the plan:
  - BillingReadsTest:112 writes `correlation_id 'c-%s'`. It fails item 7, and it runs in the account-service suite.
  - ConstraintsTest:145 writes `'corr-test'`.
  - ConstraintsTest's `RUN` template (:21-24) and :112 omit `started_at`. Item 1 then raises NOT NULL (23502) where CHECK or UNIQUE is asserted.
  - ConstraintsTest:119 inserts `reason_text`, so item 4 breaks it.
  - InternalAndMeTest and ConsumersTest use `"0".repeat(32)`, which still conforms.
- **Guard proofs that item 8 masks.** ConstraintsTest:126-138 (decided_by tests) insert CONFIRMED with no `cis_order_number`. After item 8 they are refused by the new CHECK whatever decided_by holds, so deleting the decided_by guard would no longer fail them.
- **The rule that DO UPDATE contradicts.** database.md:55-56 says the seed is idempotent with ON CONFLICT DO NOTHING, "so it never blocks a later `V2__`". Item 9 changes this for SR-10311, and the plan's doc list does not name that sentence. Flyway applies repeatables after pending versioned migrations in the same run, so V2's md5 rewrite runs before R__'s update.
- **Seed switch.** NIS-55 (Services column, open; Flyway seed switch: a seeded database must boot with SEED off) touches the same Flyway seed setup in account-service and mock-cis. Its description says payment-processor "has its own copy: tell Data".
- **Other holders of the rejection text.** NIS-50 (Later; RejectDecision.reasonText called customer-facing but stored as an ops-only note) concerns the `work_item.reason_text` that item 8 constrains.
- **The cross-schema grant.** `cis_svc` holds table-level SELECT on quarantined_row (V1:67-68). Dropping a column and widening a numeric keep table grants. No column-level grants exist today.
- **Open cards touching the same files:**
  - database.md / account-api.openapi.yaml: NIS-25, NIS-27, NIS-41, NIS-55, NIS-57, NIS-50.
  - PR #32 (NIS-17) edits mock-cis code and tests but adds no migration. Its counsel moved the order number off a V2 to avoid colliding with this card.
- **Forest tool:** not adopted here (dev-practices.json pins v1.11.0, no forest entry), so there is no forest signal.
