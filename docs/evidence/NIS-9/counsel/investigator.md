# NIS-9 (Overview and Billing screens): Investigator report

Material: the card's Implementation Plan at 5d81bb4. Code checked in the worktree at 8673b94; board, PRs and contracts on origin/main 5f5d15e (2026-12-05). Design-copy claims are UNCHECKABLE (private canvas; only the author read it).

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | Four GETs exist: /account/summary, /activity, /statements, /payments | CONFIRMED | `grep -n "^  /" contracts/account-api.openapi.yaml`: lines 80, 113, 143, 170 |
| 2 | "NIS-15 serves them later" (the four GETs) | WRONG for /account/activity | NIS-15 description: summary, statements, payments, service-addresses, addresses/check. `/account/activity` (and `/me`) is NIS-14 (card line 32: "`GET /api/account/activity`, `GET /api/me`"). |
| 3 | Money is a decimal string; negatives possible | CONFIRMED | yaml Money: `pattern: '^-?\d+\.\d{2}$'`, "Never a float" |
| 4 | Payment.postedOn is a calendar day in America/New_York | CONFIRMED | yaml Payment.postedOn description; database.md line 78 |
| 5 | Timestamps (date-time) shown in America/New_York | DIFFERS from a prior record | Contract: timestamps are RFC 3339 UTC (no display zone). NIS-4's UI restatement, "Display conventions": "Timestamps are shown in the browser's time zone; the design's 9:14 AM for 14:14Z is Eastern." Not in the D1-D17 resolution list. |
| 6 | Activity "contract's limit (50)" | CONFIRMED with detail | `limit` max 50, **default 20**; response maxItems 50. NIS-4 recorded the call as `?limit=20`. The plan does not say which limit the page sends. |
| 7 | Default examples: 4 activity rows (REQUEST, PAYMENT, BILL, REQUEST), 4 statements, 3 payments, newest first | CONFIRMED | yaml lines 135-138, 162-165, 189-191; summaries say "newest first" |
| 8 | lastPayment, newestOpenRequest, dueDate are nullable | CONFIRMED | yaml lines 886-888, 903-905 |
| 9 | "1 open request: move service" | CONFIRMED field exists; plan silent on count | `openRequestCount` (integer >= 0) is in AccountSummary; plan text derives the line from newestOpenRequest only |
| 10 | MSW serves each operation's default example; tests swap handlers | CONFIRMED | scripts/gen-api.mjs lines 4-5, 99-109; src/test/server.ts |
| 11 | Empty and error states tested via swapped handlers | CONFIRMED with detail | The four account operations carry only a `default` example. NIS-4 D12a asked for named "empty activity, statements and payments" examples; they are not in the yaml, so empty and 500 tests need hand-written `http` handlers, not `respondWith`. No 500 response is declared on these operations. |
| 12 | Session holds givenName and accountId | CONFIRMED | src/auth/session.tsx `Session` interface; renderApp `customer` fixture |
| 13 | client.ts sends no account id | CONFIRMED | src/api/client.ts lines 35-37: Accept, Authorization, Content-Type only |
| 14 | Existing `notInDemo()` snackbar | CONFIRMED (name differs) | src/feedback/NotInDemo.tsx exports `useNotInDemo()` returning the function; message "Not in this demo" |
| 15 | `formatDate`, `formatAddress` in requests/model.ts; formatDate is "the second date parser" | CONFIRMED / STALE wording | model.ts lines 190-196; formatDate already parses with no zone shift (`new Date(y, m-1, d)`). It is today the ONLY date parser in src (grep: no other `new Date(` on a date string); callers ReviewStep.tsx 45, 49 and model.test.ts 102 |
| 16 | /overview and /billing are placeholders | CONFIRMED | src/routing/routes.tsx lines 34-35 |
| 17 | theme.ts holds the palette | CONFIRMED | primary #1565C0, background #F5F7FA, text colours |
| 18 | renderApp provides a QueryClient (no retries) and real ApiProvider | CONFIRMED | src/test/renderApp.tsx |
| 19 | NIS-30 waits on this card | CONFIRMED | NIS-30 `dependencies:` includes NIS-9 |
| 20 | Live sign-in check moved here; NIS-21 is PR #14, open | CONFIRMED | `gh pr list`: #7 (NIS-8) MERGED 16:57Z; #14 (NIS-21) OPEN; NIS-21 status In Progress |
| 21 | "data, no display copy" in account-api.md | CONFIRMED | docs/contracts/account-api.md line 51 |
| 22 | Forest not adopted | CONFIRMED | dev-practices.json `notes`: "forest and review-card are not adopted yet" |
| 23 | Local vitest needs Node >= 22.15 | CONFIRMED | knowledge-base.md line 135; local `node -v` v22.23.5 |
| 24 | Design copy (card titles, "from the nightly bank file", "· bank bill pay", DETAILS on the open row only, AUTOPAY "Off") | UNCHECKABLE | private canvas; the author or John can check. NIS-4's restatement quotes the same strings ("from the nightly bank file", "· bank bill pay", Autopay fixed "Off") |
| 25 | Unflagged | CONFIRMED against the list | card-review.md §1 flags account scoping "in every service" and JWT/roles; the portal reads through the existing client and adds no auth code |

## What the material leaves out

- **Billing's data source was already recorded differently.** NIS-4's screen-by-screen (UI's own restatement, accepted by Services) says Billing: "Current bill: `amountDue` and `dueDate` come from the summary; the 'November statement' label comes from the newest statement's month. Last payment comes from the summary (D3)." The plan's chosen option 2 reads Billing from statements and payments only. The plan's option 1 discusses the trade but does not cite this record. In the seed the two agree (NIS-6: ledger balance = 128.47 = newest statement amount); they diverge whenever the balance is not the newest statement's amount.
- **amountDue is a balance**, "as database.md defines it" (yaml line 885); NIS-6 records a John VALUE decision on the balance (ledger 128.47 vs contract rule 32.27).
- **Activity has a different server card (NIS-14)** than the other reads (NIS-15); both are open (NIS-15 In Progress, NIS-14 not started). BILL activity rows come from the seed only (NIS-6 line 283). NIS-37 (open) notes `account.activity`'s PAYMENT branch does not require `file_name` while the API requires `fileName`.
- **Seed vs default example:** the seeded account has no SR-10482 (NIS-6 line 110: the demo creates it live), so on the real stack before the demo move the summary's newestOpenRequest is null and activity has three rows, not the example's four.
- **PaymentMethod** has ACH and LOCKBOX besides BANK_BILL_PAY; "Posted ... from the nightly bank file" is stated for any lastPayment regardless of method.
- **Status labels:** NIS-11's existing note (from NIS-5) says show rejection text as received, never map codes in the portal; the plan's status labels are RequestStatus labels, not reason texts. The promised note on NIS-11 about importing them is not on NIS-11 yet.
- **Other holders of the same files:** routes.tsx is also where NIS-11 (/requests/:id), NIS-12 and NIS-13 (ops placeholders) will land; all three are open in the UI lane, none In Progress. No open PR (#5, #12, #14) touches apps/portal. The forest tool is not adopted here.
- **Ops user live check:** NIS-8's note (line 300) says the ops shell was never driven in a browser; the dev mock always answers /me as `customer`. The live check with `ops` therefore needs Keycloak plus a /me source; NIS-9's own notes say a real sign-in lands on the error page until Account Service serves /me (NIS-14).
