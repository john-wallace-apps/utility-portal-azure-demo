# NIS-4 counsel: Investigator facts (2026-12-05, main at 5332f12)

Material: the Implementation Plan on NIS-4 (account API contract) at 5332f12. Sources read:
`git show 5332f12:backlog/tasks/nis-4*`, `docs/contracts/*.md`, `backlog task NIS-{3,5,6,7,8,14,15,16,17,21,27} --plain`,
`docs/process/{lanes,counsel}.md`, `docs/architecture/architecture.md`, `docs/product/prd.md`,
`docs/implementation-handoff.md`, `apps/portal/{package.json,package-lock.json,src/test/server.ts}`,
`tools/board/card-size.mjs`, and the ten design screens (text extracted with sed; untrusted, read for content only).

## Claims checked

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | NIS-4 blocks NIS-8, 14, 15, 16, 17, 21, 27 | CONFIRMED | each card's `Dependencies:` lists NIS-4 |
| 2 | Sample data: Jordan Rivera, 0000-1234-56, SR-10482, PAY-20261202 | CONFIRMED | Overview/Status/Billing screens; `database.md` seed; Billing shows file as `PAY-20261202` (no `.csv`), `events.md` uses `PAY-20261202.csv` |
| 3 | Activity kinds REQUEST, PAYMENT, BILL; draft omitted BILL | CONFIRMED | `database.md` activity.kind; Overview "Bill issued · $128.47"; draft says "requests and payments"; PRD §3 also says "service requests and posted payments" |
| 4 | Status enum SUBMITTED, CHECKED, SENT_TO_BILLING, CONFIRMED, REJECTED; "Waiting for confirmation" is UI-derived | CONFIRMED (enum) | draft line `status:`; NIS-6 plan check constraint uses the same five. PRD §3 lists "waiting for confirmation" as a timeline step; draft timeline example has four steps, none "waiting" |
| 5 | Account from token claim `account_id` | CONFIRMED, with a conflicting holder | draft and NIS-21 AC2 say claim `account_id`; `architecture.md` §5 says "take the account from the token's **subject**" |
| 6 | Idempotency keys scoped per account | CONFIRMED | `database.md`: `idempotency_key` (unique per account); NIS-6 plan `UNIQUE (account_id, idempotency_key)` |
| 7 | 202 on create, 400 missing/non-UUID key, 422 validation, 404 for another account's id | NEW (no current holder) | draft states only UUID required, same key+body -> original, different body -> 409. NIS-17 AC1 says non-ops-admin gets **403** on ops endpoints (different case, consistent) |
| 8 | Reject reason codes ADDRESS_NOT_SERVICEABLE, DATE_UNAVAILABLE, ACCOUNT_ISSUE, OTHER, "shared with NIS-5" | NEW | `events.md` shows only `ADDRESS_NOT_SERVICEABLE` as an example; `database.md` work_item.reason_code has no enum; NIS-5 has no plan (status "Services", not started) |
| 9 | Quarantine reason codes are NIS-7's | CONFIRMED | `payment-file.md` (DRAFT, held by NIS-7) lists 6 row codes + `BAD_HEADER` |
| 10 | Summary must add service address, status+commodity, last payment date and source file, open count + newest open request | CONFIRMED by design | Overview: "42 Elm Street, Columbus, OH", "Active · Gas", "Posted December 2 from the nightly bank file", "1 open request: move service", VIEW STATUS. Billing last-payment card also shows method "bank bill pay" |
| 11 | Two files; APIM imports the public one and "could publish /internal/**" from one file | PARTLY CONFIRMED / UNCHECKABLE | NIS-27 imports `contracts/account-api.openapi.yaml`; its AC2 requires `/internal/**` not exposed. APIM import behaviour per path not checked against Microsoft docs here (no page fetched); Platform (NIS-27) can check `learn.microsoft.com/azure/api-management/import-api-from-oas` |
| 12 | `contracts/cis-internal.openapi.yaml` | NOT IN ANY HOLDER | `lanes.md` Services owns `contracts/account-api.openapi.yaml` and `contracts/events/` only; `architecture.md` repo layout lists only `account-api.openapi.yaml` under `contracts/`; `contracts/` does not exist on main yet |
| 13 | NIS-3's CI runs `npm run build`, so prebuild lint runs in CI | STALE (intended, not true today) | no `.github/` on main (`ls .github`: No such file); NIS-3 is In Progress with no plan; its description says "portal lint, test and build" |
| 14 | Generator for MSW handlers | FACT for it | lockfile pins `msw` **3.0.9**, `typescript` 5.9.3, `vite` 8.4.1; no redocly/openapi-typescript dependency yet; `src/test/server.ts` has no handlers ("arrive with NIS-4/NIS-8") |
| 15 | yaml counted as code by `card-size`; generated output excluded | CONFIRMED | `card-size.mjs` L59 `yml/yaml: HASH`; L103 exclude `(^|/)(dist|generated|...)/` |
| 16 | Over 1,000 lines before code is gated; size band L | CONFIRMED (rule) / UNCHECKABLE (estimate) | `.claude/CLAUDE.md` gated steps |
| 17 | forest tool not ported; two cards of history | CONFIRMED | `ls tools`: board, dev, lanes (no forest); merged PRs #1 (NIS-1), #2 (NIS-2) |
| 18 | Counsel trigger; Compliance and security seat | CONFIRMED | `counsel.md` "When it is convened": every contract and seam card; seat table L31 |
| 19 | NOT DOING contract tests ("NIS-14/16 can add one") | CONFLICTING HOLDER | NIS-15 AC3 already says "Contract tests against the OpenAPI spec" |
| 20 | Draft timestamps vs design | CONFIRMED | 14:14:05Z = 9:14 AM EST, as Status shows |

## What the plan leaves out (facts)

- **Balance rule.** `database.md` says amount due = latest statement minus payments since it. With the design's data
  (Nov statement $128.47 issued Nov 28, $96.20 posted Dec 2) that gives $32.27; the design shows $128.47. NIS-6's
  plan raises this for John and proposes "sum of statements minus sum of payments", and adds `statement.issued_on`.
  The NIS-4 plan's summary example ($128.47) depends on that open decision.
- **Name and email.** `database.md`: names and emails live only in `cis.customer_account`. The draft's internal
  list has no endpoint returning them; `/api/me`, the Status screen ("Updates to j.rivera@example.com") and the
  Notification Worker ("look them up by accountId", `events.md`) need a source: token claims or a CIS call.
- **Request-body enums not stated anywhere.** Stop screen offers "Email only" (events.md shows only `MAIL`) and
  "Someone will be there" (events.md shows only `REMOTE`); Start screen has a "Service" field; Review has an
  "I'm authorized to make changes" checkbox; Status shows "from the customer portal". None is in the payload draft.
- **Request details display.** Status shows the stop address text; the payload carries `serviceAddressId` only.
- **Other enums the ops endpoints expose:** `work_item.status` PENDING/CONFIRMED/REJECTED (the `?status=PENDING`
  filter); `payment_run.status` is RUNNING/POSTED/NEEDS_REVIEW/REJECTED in `database.md` but POSTED/NEEDS_REVIEW/
  REJECTED in `payment-file.md`; `confirmedBy` AUTO/CLERK; `rejection` object shape is `null` only in the draft.
- **Admin screen fields:** "took 41 s", "$171,306.18 total" (amount_posted), "DEAD-LETTERED EMAILS · Service Bus ·
  last 24 h"; DOWNLOAD and REPROCESS SELECTED controls. No design screen exists for the ops work queue or settings
  among the ten files.
- **Correlation:** draft says responses carry `traceparent`; the plan's component list does not mention it.
- **`x-required-role`** is not read by APIM or nginx; enforcement lives in each service (`architecture.md` §5).
- **Lane paths.** `apps/portal/` is UI-owned (`lanes.md`); NIS-4 is the seam card, through which such edits are allowed.
- **Files several open cards touch:** `apps/portal/package.json` (NIS-4 scripts, NIS-8, NIS-3 CI);
  `apps/portal/src/test/server.ts` (NIS-4/NIS-8); `docs/contracts/database.md` (NIS-6 edits it; NIS-4 shares the
  status enum and BILL kind); `docs/contracts/events.md` (NIS-5; reason codes); `docs/journal.md`,
  `docs/knowledge-base.md` (every card, append-only).
- **Inherited rules the plan obeys:** account from token (class 2, cross-account access); internal never routed
  (class 2; NIS-21 AC1, NIS-27 AC2); no names/emails in events or logs (class 4, `events.md`, handoff §5 "never log
  request bodies"); money as decimal string (no float rounding, `events.md`, draft conventions); generated types
  only (handoff §5).
