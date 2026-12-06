# NIS-37 counsel: Architect (plan v1, 99ef969)

Read 2026-12-06 against main 1fd033e, the Investigator's report, database.md, account-api.openapi.yaml, lanes.md, ADR-005/006.

## My read

The seam is right: one V2 per schema, run by each service's own login (ADR-005; database.md:56-57, where each login owns its tables, so the DROP COLUMN and ALTER TYPE are allowed). Nothing here assumes localhost, a port or a path. md5() and the ALTERs are plain Postgres and work the same on Flexible Server. No Azure database sits at V1 yet: NIS-34 (Azure Postgres roles and schemas) is not Done. So the upgrade test (item 13) protects local volumes today and Azure later. The lanes hold too: the processor, the migrations and both seeds are Data's (lanes.md:12). The one file outside the lane is the account-service test BillingReadsTest:112 (Investigator), which item 7 breaks. It is a one-line fix to a conforming id; tell Services in the PR.

**Challenging the frame.** The plan frames the card as "a list of values the DB accepts that the API calls impossible". The Investigator's inventory shows a second holder of the same fault that the plan dismisses: mock-cis R__seed.sql:80-88 seeds work_item SR-10311 with no `meterAccess`. NIS-17 (Mock CIS work queue, PR #32) serves that payload as `WorkItem.details`, which requires meterAccess. "The CIS never needed it" covers the event, not the API. The better frame is **"every seeded row that an API serves conforms to that API"**. That puts both SR-10311 seeds under SeedTest's ContractOracle check, not only the account one. It costs about 5 seed lines and 5 test lines. The schema sets no `additionalProperties: false`, so the extra keys (requestId, accountId, submittedAt) are fine. The rest of the frame holds: I tried "this is a validation-layer problem, not a schema one" and rejected it, because database.md makes the migrations the source of truth and the API enums are the contract's own words.

**Item 4: drop, not nullable, and finish the job.** Once the column is gone, PaymentReason's texts have no consumer. Keeping them leaves a dead copy that PaymentReasonContractTest still guards. So delete the texts and make the test compare codes only, against payment-file.md (or the API's QuarantinedRow enum). That leaves two holders: payment-file.md (the home) and the portal's display.ts:204, which the contract names as the display home ("the portal maps them") and display.test.ts checks against the doc. The plan's "What already knows this" should list the portal copy (the Investigator's 4th copy) and why it stays.

**The new CHECK copies of the enums.** RejectReasonCode will be held by the API, contracts-java and two CHECKs, plus statusReason's CHECK. Grade by inspection: MINOR. The count half is met, but forest is not adopted, so there is no measured signal. A guard copy in the database is legitimate, but an untested hand copy drifts silently when the API adds a code: the CHECK then refuses a valid write at runtime, and on the reject path that is a failed request. The cheap answer: ConstraintsTest reads each enum from contracts/account-api.openapi.yaml, inserts every member and expects it accepted, and inserts one non-member and expects it refused. That makes the API the one home and the CHECK a tested copy. Rough size: 25 test lines.

**The seed rule change.** database.md:55-56 says the seed uses DO NOTHING "so it never blocks a later V2". Item 9's DO UPDATE departs from that, so the sentence must change in the same PR, scoped: "DO UPDATE only on named demo rows whose payload a contract change fixed". It is not an ADR, since it is a rule inside one contract doc. The ordering is safe (V2's md5 rewrite runs before R__). Apply the same treatment to the CIS work_item row.

## Smallest right version

The plan as written, plus: (1) the CIS seed fix and its SeedTest case; (2) PaymentReason's texts removed; (3) the enum drift test; (4) the database.md seed sentence amended. Adds about 40 lines (mostly test). Still M.

## Slope

Healthy: it removes one copy (reason_text, and with it PaymentReason's texts) and closes the seed/API mismatch. Without the drift test it adds three untested copies of API enums. With it, the copies become guarded.

## Recommendation (ranked)

1. Widen the frame to "seeded rows served by an API conform": fix the CIS SR-10311 seed and test it.
2. Add the enum drift test, so each CHECK is tested against the API's enum, not hand-matched.
3. Drop reason_text and PaymentReason's texts; amend database.md's DO NOTHING sentence.

## What would change my mind

- If Services plans to generate the CHECKs or a shared enum table from the spec soon, drop item 2 for that card.
- If NIS-17 (PR #32) stops serving `work_item.payload` as `details`, item 1 shrinks to the account seed.
