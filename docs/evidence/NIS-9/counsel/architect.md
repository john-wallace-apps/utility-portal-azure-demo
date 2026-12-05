# NIS-9 (Overview and Billing screens): Architect

Plan at 5d81bb4; code at 8673b94; contracts and cards on origin/main (2026-12-05). The Investigator's corrections are taken as fact (activity is NIS-14, not NIS-15; `limit` default 20; no named empty examples in the yaml).

## Read

The seam is honoured. The plan reads four ratified GETs through the generated client, sends no account id, uses generated types, and adds no contract change. All paths are `apps/portal/` (UI lane, lanes.md line 10). Nothing assumes localhost or a port: the base URL comes from config, and MSW is test/dev only. It survives Azure (ADR-006) unchanged. One real problem and three small duplicates.

**1. Billing's chosen data source departs from the ratified record and breaks the demo's climax (the main point).** account-api.md "What the screens call" says Billing calls `GET /account/summary`, statements and payments. NIS-4's restatement (line 139) says CURRENT BILL is `amountDue` and `dueDate` from the summary, the month label from the newest statement, and LAST PAYMENT from the summary (D3). The plan's option 2 drops the summary from Billing and shows the newest statement's amount as the current bill. These diverge exactly when the demo makes its point. payment-file.md: `PAY-20261204.csv` is "the live demo drop" and row 117 "takes Jordan's balance to 0.00". After the drop, Overview says AMOUNT DUE $0.00 and Billing says CURRENT BILL $128.47 "due Dec 18", side by side, on the screen the payment-file story ends on. Option 1's drawback ("mixes the balance with the newest statement's month") is the recorded and correct meaning: the amount due is the balance (PRD line 83, database.md).
**Challenging the frame:** the plan frames it as "each panel reads the same source as its table". The better frame is "each displayed fact has one source". Amount due = `summary.amountDue` on both pages. Last payment = `summary.lastPayment` on both pages, not "the newest row of /payments", which is a second decider of the same fact. The statement label = statements. With TanStack Query the shared `['account','summary']` key is cached from Overview, so this costs nothing. A failed summary greys out two cards, not the tables, so AC #2's per-panel states still hold. Size: about the same, maybe +10 lines.

**2. RequestType labels already have a home.** `TYPE_TITLES` in `src/pages/requests/TypeStep.tsx` line 4 ("Move service" and the others). The plan adds "labels for ... RequestType" in display.ts, which makes a second holder (the Investigator did not list it). Move `TYPE_TITLES` into display.ts and have TypeStep import it, in this card.

**3. Open-request count.** The contract carries `openRequestCount`. Derive "N open request(s)" from it, not from whether `newestOpenRequest` is non-null. Otherwise the portal re-decides a fact the server already states.

**4. Time zone departs from a recorded convention.** NIS-4 "Display conventions" says timestamps show in the browser's zone. The plan fixes America/New_York. I think the plan's choice is better: Payment.postedOn is already defined as a New York day, and a fixed zone keeps tests the same on a UTC CI runner. But it reverses a recorded decision silently. Say so in the plan and in the display.ts doc comment, and add a knowledge-base line. It does not need an ADR or a contract change.

Smaller points: name the activity call `?limit=20` as NIS-4 recorded, so it is explicit. Correct "NIS-15 serves them later" to NIS-14 (activity, /me) and NIS-15 (the rest). Type hand-written test bodies (the empty lists, the 500 problem) as `components['schemas']`. Do not add the D12a named examples to the yaml here: that is a gated contract change.

**Live check (the plan carries it).** /me is NIS-14's. Do not build a dev-only /me that decodes the token to make the `ops` check pass. That would be a second home for claim normalisation, which the Account Service owns (account-api.md "Account from the token"), and a local shortcut with no Azure counterpart. If NIS-14 has not landed, the check is the Keycloak sign-in/out round trip plus the expected error page, recorded as such, or John's word, as the plan already allows.

## Smallest right version

The plan as written, with fixes 1 to 3 in the code and 4 in the text. About 420 lines, unchanged.

## Slope

CLEAN by §3. No concern has 3 or more holders and no signal is measured. But two of the plan's own additions (the current-bill and last-payment deciders, the type labels) would create second holders. Fix them before they exist. Debt "removes one" is overstated: `formatDate` already parses with no shift (Investigator #15). Moving it onto `parseDay` is tidying, not debt removal.

## Recommendation (ranked)

1. Billing reads the summary for CURRENT BILL (amount, due date) and LAST PAYMENT, as account-api.md and NIS-4 record. Statements give the month label and the table, payments give the table. Add a Vitest case: summary amountDue "0.00" with a newest statement of "128.47" shows $0.00 on Billing.
2. One home for RequestType labels: move `TYPE_TITLES` into display.ts. Write the promised note on NIS-11 (status and chip labels to import).
3. Record the America/New_York choice as a deliberate change to NIS-4's display convention, and use `openRequestCount` for the count.

## What would change my mind

On 1: if John or the design says CURRENT BILL means "the newest statement's amount", shown even after it is paid, with its own paid state. Then option 2 is right, but the card needs a "Paid" marker so $0.00 due and $128.47 bill do not contradict each other on stage. On 4: if John prefers the viewer's zone for an Azure-hosted demo seen from elsewhere.
