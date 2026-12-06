# NIS-13 counsel: Investigator

Plan at 348efea, checked 2026-12-05 21:38 ET against the worktree `wt/NIS-13` (HEAD 563d4c9) and the board on origin/main c6107f5 (read with `git show`, because the `backlog` CLI is not on PATH in this shell).
**Design: UNCHECKABLE.** I have no claude-artifacts tool, so I could not open Admin.dc.html. Design facts below come from earlier counsel reports that did read it (NIS-4, NIS-6 investigators) and from the NIS-7 UI restatement.

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Endpoints `/ops/payment-runs` (newest first), `/{runId}/quarantine`, `/ops/dead-letters/summary` | CONFIRMED | account-api.openapi.yaml:548, 580, 612. Server `/api`. Line 14: "`/api/ops/**` is served by the Mock CIS" |
| 2 | "on MSW until NIS-19 and NIS-17 serve it" | STALE | NIS-19 (payment processor) is Done, merged f2572bc. It writes payment_ops and serves no read API. The read endpoints are NIS-17's alone (card line 28: "payment-runs and quarantine read endpoints (reading payment_ops), dead-letter summary"). NIS-17 (Mock CIS) is queued in Services, not started, and depends on NIS-14 |
| 3 | Fields: rowsQuarantined, postedAmount, statusReason, amountRaw "never parsed", detail ops-only | CONFIRMED | Schema lines 1174-1200. rowsTotal and rowsQuarantined are nullable; so are accountId and amountRaw |
| 4 | Tile "2:07 AM" | WRONG against the examples | Formatting each example instant in Eastern time gives "2:06 AM" every time (07:06:00Z, 07:06:02Z, 07:06:43Z, run with `node` toLocaleTimeString). Intl truncates seconds; it does not round. The design may say 2:07, but I could not check |
| 5 | "Dec 4 · took 41 s" | CONFIRMED | startedAt 07:06:02Z to finishedAt 07:06:43Z is 41 s. receivedAt to finishedAt is 43 s |
| 6 | "1,842", "$171,306.18 total", "3 rows", "1 · last 24 h" | CONFIRMED | The default examples: rowsPosted 1842, postedAmount '171306.18', rowsQuarantined 3, emails {count 1, windowHours 24}. formatMoney gives $171,306.18 |
| 7 | REJECTED run has em dashes and a "Rejected · bad header" chip | Data CONFIRMED; the text has no holder | The example has rowsTotal and rowsQuarantined null and statusReason BAD_HEADER. payment-file.md gives no ops text for BAD_HEADER (only the code), so "bad header" would live only in the portal |
| 8 | Six quarantine texts in payment-file.md; the contract says "the portal maps them" | CONFIRMED | payment-file.md lines 59-66. The schema's reasonCode description says "the portal maps them to its texts" |
| 9 | "the portal copy is the second text holder" | WRONG | It would be the third. services/payment-processor/.../PaymentReason.java holds the six texts, and they fill `payment_ops.quarantined_row.reason_text` (NOT NULL, V1__payment_ops_schema.sql:42; database.md:92). PaymentReasonContractTest already parses payment-file.md with the regex `^\| QUARANTINED \| \`([A-Z_]+)\` \| (.+?) \|$`. The API does not expose reason_text |
| 10 | Option B "widens gen-api's inputs again" | CONFIRMED | gen-api.mjs:26 already reads the rejected event schema, and emits REJECT_REASON_TEXT (NIS-12) |
| 11 | The guard test "accepts any h1 today"; expectNoOpsScreen has `/arrives with NIS-13/` | CONFIRMED | guard.test.tsx:80 and :20. The work queue is pinned literally at :100-118 |
| 12 | "after this card no ops route uses PlaceholderPage" | CONFIRMED, and more | routes.tsx:49 is PlaceholderPage's only use in the app, so after this card nothing renders it |
| 13 | Unit test "sends an ops-only user to the ops console" covers the redirect | CONFIRMED | guard.test.tsx:145. It asserts `getByRole('heading', { name: 'Payment file runs' })` synchronously, so it ties the new page's heading text and its first render. homeFor sends ops-only users to /ops/payment-files (session.tsx:55) |
| 14 | NIS-14 serving /me is In Progress (Services) | CONFIRMED | Status In Progress. `GET /api/me` is in its scope (card lines 32 and 58). NIS-21 is Done |
| 15 | Blocks NIS-30 | CONFIRMED | NIS-30's dependencies list NIS-13 |
| 16 | Design texts differ from the contract ("Amount isn't a number") | CONFIRMED from the record | NIS-7 card line 177 quotes Admin.dc.html |
| 17 | Snackbar "Not in this demo", dismisses itself | CONFIRMED | NotInDemo.tsx:17 and :19 (autoHideDuration 4000) |
| 18 | A quarantine 404 uses QueryPanel's notFound | CONFIRMED | panels.tsx QueryPanel. NIS-17 AC #10: a non-uuid runId is 404 |
| 19 | The card header says "Counsel: no"; the plan convenes it as M | AS STATED | Card description line 2 versus the plan's size |

## What the plan leaves out (facts)

- **Inherited rule not cited.** NIS-7's UI restatement (card line 180): "An unknown code shows the raw code, never a blank." The column header reads "Row" (line 181). The plan's `Record<reasonCode, string>` has no fallback.
- **Nulls with no stated display:** `accountId` and `amountRaw` can be null; `rowsQuarantined` is null on REJECTED and RUNNING runs. "The newest run with rowsQuarantined > 0" has to treat null.
- **RUNNING is a listed state.** The API has a named `running` example (finishedAt null, rowsTotal null, postedAmount '0.00'). database.md:91 and 96 cover the same state. The plan's tiles ("the newest run") and paymentRunChip do not say what a RUNNING or REJECTED newest run shows.
- **`limit`:** the default is 20 and the maximum 50 (openapi :652-656). NIS-4's restatement asked for `?limit=10`. The plan does not name a value.
- **The design shows row numbers as "1,503"** (NIS-6 investigator line 15, quoting Admin.dc.html). The plan does not say how ROW is formatted.
- **detail carries a full run uuid** ("Already posted 2026-12-03 in 00000000-…-1203"). It is ops-only, ids and dates per the contract.
- **A text with no contract home:** BAD_HEADER's chip text (claim 7).
- **Events dead-letter count:** returned by the API; not drawn, per the plan's NOT DOING.
- **Files other open cards touch:** NIS-49 (portal follow-ups, UI, queued behind NIS-13) edits `guard.test.tsx`. It replaces the fixed 50 ms `settle()`, which "can pass vacuously" (NIS-12 F2). The pinned test this plan adds uses that same settle pattern. No other open card names `display.ts`, `routes.tsx` or `src/ops/queries.ts`.
- **Forest tool:** not adopted in this project.
