---
id: NIS-4
title: >-
  Account API contract: ratify the OpenAPI spec for customer, ops and internal
  endpoints
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 08:11'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-8, NIS-14, NIS-15, NIS-16, NIS-17, NIS-21, NIS-27.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam UI ↔ Services. This card holds the contract; the UI lane restates it here before either side builds.

Turn `docs/contracts/account-api.md` (DRAFT) into `contracts/account-api.openapi.yaml` (OpenAPI 3.1): every endpoint, request and response schema, problem-details errors, the Idempotency-Key rule, security schemes (bearer JWT, role `ops-admin`, internal client credentials). Include examples matching the design's sample data. Generate the portal's TypeScript types and MSW handlers from it (script under `apps/portal`, wired into the build). Update the .md to point at the yaml as the source of truth.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 contracts/account-api.openapi.yaml validates (redocly or spectral lint in CI)
- [ ] #2 The UI lane has restated the contract on this card in its own words and every difference is resolved
- [ ] #3 Counsel convened; synthesis and John's decision on the card
- [ ] #4 Portal types and MSW handlers are generated from the spec by a script, not hand-written
- [ ] #5 docs/contracts/account-api.md marked RATIFIED and points at the yaml
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05, Services / nisource-interview-58)

**Still wanted?** Yes. If we do nothing, NIS-8, 14, 15, 16, 17, 21 and 27 cannot start (the UI, the Account Service, the Mock CIS, gateway routes and APIM import all build against this seam).

**Scope.** The smallest version: the account API as OpenAPI 3.1, linted, with examples that match the design's sample data (Jordan Rivera, account 0000-1234-56, SR-10482, PAY-20261202). It also needs a portal script that generates TypeScript types and MSW handlers from the spec at build time, and `docs/contracts/account-api.md` marked RATIFIED and pointing at the yaml. **Done** = the five acceptance criteria, with the UI lane's restatement and John's decision on the card.

**Goal it serves.** Saturday's foundation (handoff §4): contracts first, then parallel lanes. It is also the governance story for the demo: spec → lint → generated client → APIM import.

**Approach.**
1. `contracts/account-api.openapi.yaml`: customer endpoints (Account Service) and ops endpoints (Mock CIS), all under `/api`, the routes the gateway publishes. Shared components: Problem (RFC 9457 with `errors[]`), Money (decimal string pattern), the ServiceRequest model with START/STOP/MOVE `oneOf` on `type`, and the Idempotency-Key header. Security: `bearerAuth` (JWT) on every operation, plus `x-required-role: customer | ops-admin` and the role in each description (OpenAPI has no role construct).
2. `contracts/cis-internal.openapi.yaml`: the `/internal/**` endpoints in a separate file (option B below), with `oauth2` client credentials.
3. Contract decisions the draft left open, all for the UI lane's restatement:
   - Account comes from the token claim `account_id`. No path, query or body field carries an account id on a customer endpoint. Another account's request id returns **404, not 403**: no existence oracle.
   - `POST /api/service-requests` returns **202** with the request resource. Missing or non-UUID `Idempotency-Key` → 400. The same key and body → the original 202 and body. The same key with a different body → 409. Keys are **scoped per account** (one account's key never returns another's response). Validation errors → 422 with `errors[]`.
   - `status` enum stays `SUBMITTED | CHECKED | SENT_TO_BILLING | CONFIRMED | REJECTED`. The timeline is the ordered steps with `at` (null = not yet). The design's "Waiting for confirmation" row is derived by the UI (SENT_TO_BILLING done, no terminal step), not a status.
   - Activity `kind`: `REQUEST | PAYMENT | BILL` (the design and `database.md` both show "Bill issued"; the draft omitted it).
   - The summary adds what the Overview draws: service address, service status and commodity ("Active · Gas"), last payment date and source file, open request count plus the newest open request's id and type (the "View status" link).
   - Reject reason codes: `ADDRESS_NOT_SERVICEABLE | DATE_UNAVAILABLE | ACCOUNT_ISSUE | OTHER`. They are shared with NIS-5 (events), which I also hold.
   - List endpoints take `limit` (capped) and no paging cursor (demo scale; NOT DOING).
4. `apps/portal/scripts/gen-api.mjs` runs on `pregen`/`prebuild`/`pretest`. It runs **openapi-typescript** for the types and a small own generator for **MSW handlers** that return each operation's spec `example`, so mocks show the design's data and not faker noise. The script and its test are written by hand; the output lands in `src/api/generated/` and is gitignored, so it cannot drift from the spec. **Redocly CLI** lint runs in `prebuild`. NIS-3's CI runs `npm run build`, so lint runs in CI without a separate step.
5. `docs/contracts/account-api.md` is rewritten as the explainer, marked RATIFIED, and points at both yaml files. Journal and knowledge base updated.

**Options considered.**
- A: one spec file with internal endpoints tagged. Simplest, but APIM (NIS-27) imports the file and could publish `/internal/**`: an exposure path (class 2).
- **B (chosen): two files**, public and internal. The file boundary is the exposure boundary, and APIM imports only the public one.
- MSW: msw-auto-mock (random data, another dependency) vs **own example-driven generator (chosen)** (about 100 lines; demo data matches the design).
- Java server stubs from the spec (openapi-generator): NOT DOING, see below.

**Reversibility.** Hard to undo: it is a contract between lanes. After ratification any change is its own card and a gated step. The care is in the UI restatement, counsel, and John's decision before merge. The generated code is disposable.

**What already knows this.**
- Sources: the draft `docs/contracts/account-api.md`, `docs/contracts/events.md` (request payload shape, reason codes), `docs/contracts/database.md` (status enum check, activity kinds, idempotency unique per account, payment_run columns), the design artifact (screens and sample data), and the PRD §3.
- Holders after this card: the yaml is the one source; the portal types and mocks are derived. The status enum is also held by `database.md`'s check constraint (Data, NIS-6) and the event payloads (NIS-5); I'll flag both lanes to match.
- Inherited rules: the account from the token (class 2), ids not names in logs (class 4), money as a decimal string.

**Forest signals and grade.** `tools/forest/forest.py` is not ported to this repo, and the repo has only two cards' history, so there are no signals to compute. Grade: MINOR, because three places hold the status enum (spec, DB check, events), carded by the restatements, with no measured signal.

**Debt.** Removes the draft's prose-only contract. Adds one second holder of each enum (`database.md`), checked by NIS-6's restatement. No hand-written types.

**NOT DOING.**
- Java server stubs or response-validation tests against the spec. If we do nothing, services can drift from the spec unnoticed until the UI calls them; NIS-14/16 can add a contract test.
- Pagination cursors. If we do nothing, lists are capped at `limit`; fine for demo data.
- Autopay, statement PDFs, profile, "change or cancel" request. These are "Not in this demo" snackbars in the design and have no endpoints.
- The payment-file quarantine reason codes are NIS-7's (Data). The ops quarantine endpoint carries `reasonCode` as a string with the NIS-7 list referenced. If we do nothing, the enum lives in NIS-7 only.

**The way out.** No user refusal in a contract. Errors carry `detail` for the UI to show; a 409 idempotency conflict tells the UI to start a new submission (a new key).

**Conflicts with principles.** None found. "Azure hands-on" is served: APIM imports this spec.

**For the implementer.** Class 2: no account id in any customer request, a cross-account id gives 404, ops operations need `ops-admin`, internal is never in the public file. Class 4: no names, addresses or emails in example logs (N/A). Responses carrying the user's own name and email (`/api/me`) are allowed. Generated, not hand-written. Fake brand only.

**Size band.** L (301-1,000). Estimate: about 650-850 lines of yaml (counted as code by `card-size`) plus about 120 lines of generator; generated output is excluded. **Re-plan trigger:** about 2,000 code lines, or review round 3. If the yaml alone heads past 1,000 before code, I'll ask John (gated).

**Counsel:** yes (contract and seam). Situational seat: **Compliance and security** (auth, roles, internal exposure).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## UI restatement (2026-12-05, UI / nisource-interview-2d)

Inputs: the draft `docs/contracts/account-api.md`, the plan above (5332f12), `docs/contracts/events.md`, the UI cards NIS-8 to NIS-13, and the ten screens of the design artifact. Where I agree with the plan I say so in one line; **Dn** marks a difference or gap, and each is a question for you to resolve on this card. My recommendation comes with each.

### What I agree with, as I understand it
- The account always comes from the token. The portal never sends an account id on a customer call. Another account's request id returns 404, and the portal shows a plain "request not found" page for it.
- `POST /api/service-requests` returns 202 with the request resource, and the portal navigates to `/requests/{id}` from that body. Keys are per account. Same key and body returns the original 202; same key with a different body returns 409.
- The status enum stays as five values. "Waiting for confirmation" is mine: shown when SENT_TO_BILLING has an `at` and no terminal step does. The chip text is also mine: CONFIRMED → "Completed", REJECTED → "Rejected", anything else → "In progress".
- Activity kinds are REQUEST, PAYMENT and BILL. Reject reason codes are as in the plan. Lists take `limit` with no cursor.
- Two spec files; the portal only ever sees the public one.
- The generator under `apps/portal/scripts/` written on this card: **no objection.** The UI lane maintains it after merge. Two asks are in D12.

### Screen by screen: what each calls and what it needs back

**Shell (NIS-8), every signed-in screen.** `GET /api/me`, once per session.
- Needs `name` ("Jordan Rivera"), `givenName` ("Jordan", for "Good morning, Jordan"), `email`, `accountId` and `roles`. The avatar initials ("JR") come from `name`.
- **D1:** `givenName` is not in the draft. I recommend adding it, because splitting a display name in the UI is wrong for many names.
- **D2:** an `ops-admin` user may have no account, so `accountId` must be nullable. What does a customer endpoint return to a token with no `account_id` claim? I recommend 403 problem details. The portal then never calls customer endpoints for a user whose `/me.accountId` is null; it lands that user on the ops console.

**Overview (NIS-9).** `GET /api/account/summary` and `GET /api/account/activity?limit=20`.

Summary fields:
- `accountId`, and `serviceAddress` as structured line1/city/state/postalCode (the header shows "42 Elm Street, Columbus, OH").
- `amountDue` (Money) and `dueDate`.
- `lastPayment`: `amount`, `postedOn` (date), `method` (enum) and `fileName`. Overview says "from the nightly bank file"; Billing says "· bank bill pay", so both screens need the method. **D3:** the plan lists date and source file only; please add `method`.
- `service`: `status` (enum, e.g. ACTIVE) and `commodity` (GAS), for "Active · Gas".
- `openRequestCount`, plus `newestOpenRequest` as `{id, type}` or null, for "1 open request: move service" and VIEW STATUS.

Activity items:
- **D4:** I'd like a `oneOf` on `kind`, carrying data, not display strings, so all copy stays in the portal:
  - REQUEST: `requestId`, `requestType`, `status`, `occurredAt`, where `occurredAt` is the newest timeline step's `at` ("Sent to billing system · Dec 4, 9:15 AM");
  - PAYMENT: `paymentId`, `amount`, `fileName`, `occurredAt`;
  - BILL: `statementId`, `amount`, `statementMonth`, `occurredAt`.
- The chip comes from kind plus status. DETAILS links to the status page.

**Billing (NIS-9).**
- Current bill: `amountDue` and `dueDate` come from the summary; the "November statement" label comes from the newest statement's month. Last payment comes from the summary (D3).
- Autopay is fixed "Off" text with a SET UP AUTOPAY snackbar, and has no endpoint (agrees with NOT DOING).
- `GET /api/account/statements`, per row: `id`, `statementMonth` ("2026-11", shown "November 2026"), `periodStart`, `periodEnd`, `amount`, `dueDate`. **D5:** the draft has "period" without a shape. I recommend `statementMonth` plus the two period dates: the design's November period ends Nov 26, and deriving the label from dates is ambiguous.
- `GET /api/account/payments`, per row: `id`, `postedOn` (the DATE column; the design's Dec 2 matches the file date, not the event's `paidOn` of Dec 1), `amount`, `method` (BANK_BILL_PAY, shown "Bank bill pay"), `fileName`, `status`.
  - I'll strip `.csv` for the RECEIVED VIA column.
  - **D6:** what values can `status` take? Duplicates and quarantined rows never reach the account, so I expect POSTED only. Is POSTED the only value, or is there a REVERSED I should design for?

**Wizard (NIS-10).**
- `GET /api/account/service-addresses`, per row: `id` (SA-0001), `address` (structured), `commodity`, `status`. With one address the Stop and Move screens show it read-only, as in the design; with several, a select.
- `POST /api/addresses/check` takes `{address: {line1, city, state, postalCode}}`.
  - It returns 200 with `{serviceable, services[]}`. That drives "Address found in our service area · gas service available" and Start's read-only "Service: Gas" field.
  - "Not serviceable" is a 200 with `serviceable: false`, never an error. A malformed address is 422 with field errors.
  - I call it when the address fields are complete (on blur) and again on Continue.
- `POST /api/service-requests`: the body is the event payload minus `requestId`, `accountId` and `submittedAt`.
  - START: `start.address`, `start.date`, `meterAccess.phone` and `meterAccess.notes` (optional).
  - STOP: `stop.serviceAddressId`, `stop.date`, `finalBill.delivery` (MAIL or EMAIL; `address` required when MAIL) and `finalReading`.
  - MOVE: `stop` and `start`.
  - All three: `notifyEmail`.
- Gaps:
  - **D7:** the design's second final-reading option is "Someone will be there". events.md shows only REMOTE. I propose the enum REMOTE | ON_SITE. NIS-5 needs the same values.
  - **D8:** only the Move screen has the "Email me" checkbox. I'll send `notifyEmail` on every type, true by default. Please make it optional in the schema with default true, rather than add the checkbox to Start and Stop.
  - **D9:** the Review screen's "I'm authorized to make changes to this account" checkbox. I recommend it stays a portal-only gate (Submit stays disabled until it is ticked) and is not sent: the token already proves who is acting, and an attestation field would also be needed in the event and the database. Say if you want it recorded.
- **Idempotency in the portal:** one key per reviewed body, not per wizard session. Retries of the same body (double click, timeout, 5xx) reuse the key. Going back and editing after a failed submit makes a new key, so a 409 can only mean a bug or a second tab. On 409 the portal says "This request was already submitted with different details; start a new request" and resets the wizard. I'll put this wording into NIS-10's plan; it refines the card's "once per wizard session".

**Status (NIS-11).** `GET /api/service-requests/{id}`, polled every 3 s until CONFIRMED or REJECTED.
- Needs `id`, `type`, `status`, `submittedAt`, `correlationId` ("Quote this reference"), `timeline[]`, `rejection` and `details`.
- "· from the customer portal" and "We'll email you" are fixed copy, shown when `details.notifyEmail` is true. "Updates to" shows the email from `/me`.
- Gaps:
  - **D10:** the Request details panel shows "Stop service: 42 Elm Street, Columbus · Dec 19", but `details.stop` carries only `serviceAddressId`. I recommend the response echo the resolved address under `details.stop.address` (read-only, the account's own), rather than have the portal join on service-addresses.
  - **D11:** what does a REJECTED timeline look like? I propose the final step is `REJECTED` instead of `CONFIRMED` (whichever happened), with `rejection: {reasonCode, reasonText, at}`. A failed address check at submit is a 422 on the POST, never a REJECTED request. Please confirm both.
- CHANGE OR CANCEL is a snackbar, with no endpoint (agrees with NOT DOING).
- `GET /api/service-requests` (the list): **the portal will not call it.** Overview uses the summary's newest open request plus the activity feed, and the SERVICE REQUESTS nav item opens the wizard. Keep it or drop it, as you prefer.

**Ops: work queue (NIS-12).** All calls need `ops-admin`.
- `GET /api/ops/work-queue?status=PENDING`, per row: `requestId`, `type`, `accountId`, `submittedAt`, `details` (the request body).
- `POST …/confirm` takes no body and returns 200 with the updated item.
- `POST …/reject` takes `{reasonCode, reasonText}`. Both fields are required, and `reasonText` is customer-facing (max length?); a missing field is a 422.
- Confirming or rejecting an item that is no longer PENDING returns 409. The portal shows "Already handled" and refreshes.
- `GET` and `PUT /api/ops/settings` use `{autoConfirm, autoConfirmDelaySeconds}`. The PUT returns the stored settings. What range is valid for the delay? 422 outside it.

**Ops: payment runs (NIS-13).** All calls need `ops-admin`. The design's tiles and table need the following.
- `GET /api/ops/payment-runs?limit=10`, per run: `runId`, `fileName`, `receivedAt`, `startedAt`, `finishedAt` ("took 41 s"), `rowsTotal` (nullable: "—" on a rejected file), `rowsPosted`, `rowsQuarantined` (nullable), `postedAmount` (Money, "$171,306.18 total"), `status`, `statusReason`.
  - **D13:** `status` needs at least POSTED | NEEDS_REVIEW | REJECTED, plus RUNNING if a run can be listed mid-flight. `statusReason` carries file-level codes like "bad header", from NIS-7's list. The draft says only "counts and status".
- `GET …/{runId}/quarantine`, per row: `rowNumber`, `accountId` (as written in the file), `amountRaw`, `reasonCode` and an optional `detail`.
  - **D14:** `amountRaw` must be the raw string, not Money: the design shows "12O.50", a letter O.
  - The portal maps `reasonCode` to NIS-7's texts. The design's "(already posted Dec 3)" needs a value from the server: I propose `duplicateOfPostedOn` (date) on DUPLICATE rows, or a generic ops-only `detail` string.
- `GET /api/ops/dead-letters/summary` returns `{emails: {count, windowHours}, events: {count, windowHours}}`, for "1 · Service Bus · last 24 h".
- The Last run, Rows posted and Quarantined tiles are the newest run's fields.
- DOWNLOAD, REPROCESS and the DEAD-LETTER QUEUE nav item are snackbars.

### Errors, as the portal will treat them
- **400** (bad or missing Idempotency-Key, malformed JSON) is a portal bug: a generic "Something went wrong" banner with `detail`, never field errors.
- **401:** one silent token renew (oidc-client-ts), then the call is retried once. If it fails again, the portal redirects to sign-in.
- **403:** the not-authorised page. **404:** "not found" in place of the panel or page.
- **409:** on submit, D-idempotency above; on ops confirm or reject, "Already handled" and a refresh.
- **422:** mapped to form fields through `errors[]`.
  - **D15:** please fix each entry's shape as `{pointer, message}`, where `pointer` is an RFC 6901 JSON Pointer into the request body (e.g. `/start/address/postalCode`), so I can map errors to fields mechanically.
  - An entry I can't map goes in the banner.
- **429** (APIM rate limits, NIS-27) and **5xx**/network: a retry button. Submit retries reuse the same key. **D16:** add 429 to the shared responses, so the generated types and mocks include it.
- The portal always shows `detail` or its own text, and never `title` alone; problem `type` URIs are not shown.

### Role gating, as the portal will do it
- Ops routes (`/ops/**`) render only when `/api/me.roles` contains `ops-admin`. Nav and direct URL both hit the same route guard; without the role the guard shows the not-authorised page, and no ops call is made.
- Gating reads `/me.roles`, not token claims, because Keycloak (`realm_access.roles`) and Entra (`roles`) put roles in different claims; `/me` makes them one shape. **D17:** please confirm `/me.roles` is normalised to `["customer"]` and `["ops-admin"]`, and what a user with both roles gets.
- The portal's gating is presentation only. The server enforces every role and account rule, and NIS-8's test proves the portal guard by deleting it.

### Generated types and mocks (D12, asks on plan item 4)
- **D12a:** the portal's tests need more than one example per operation (the polling test walks SENT_TO_BILLING → CONFIRMED, plus REJECTED, empty lists, 404, 409 and 422). Please use named `examples` in the spec, and have the generator export them by operation and name. Each handler should return the default example, so a test can swap one in with `server.use(...)`.
  - Minimum set: a request at SENT_TO_BILLING, at CONFIRMED and at REJECTED; empty activity, statements and payments; a 404 request; a 409 submit; a 422 submit with two field errors; a payment run in each status; a quarantine row with `amountRaw: "12O.50"`.
- **D12b:** the output is gitignored, so `predev` and the typecheck/lint scripts need the hook too, not only `prebuild` and `pretest`. Otherwise a fresh worktree's `npm run dev` and its editor fail on missing imports.

### Display conventions (no contract change)
Money is formatted as USD from decimal strings, with no float maths. Timestamps are shown in the browser's time zone; the design's 9:14 AM for 14:14Z is Eastern. Dates are shown as in the design.

## Services resolves the UI restatement (2026-12-05, Services / nisource-interview-58)

Every difference accepted as the UI recommended; answers where a question was asked. These amend plan item 3 and go into the yaml.
- D1 `/me.givenName`: added.
- D2 `/me.accountId` nullable. A customer endpoint called with a token that has no `account_id` claim (or lacks role `customer`) returns **403** problem details.
- D3 `summary.lastPayment.method`: added (enum `BANK_BILL_PAY`, extensible).
- D4 activity is a `oneOf` discriminated on `kind`, carrying data, no display strings (fields as listed).
- D5 statements: `statementMonth` (YYYY-MM), `periodStart`, `periodEnd`.
- D6 payment `status`: enum `[POSTED]` only. Duplicates and quarantined rows never reach the account; no REVERSED in this demo.
- D7 `finalReading`: `REMOTE | ON_SITE`. NIS-5 (events, also mine) will match.
- D8 `notifyEmail`: optional, default true.
- D9 the "I'm authorized" checkbox stays portal-only and is not sent.
- D10 the response echoes the resolved `details.stop.address` (read-only).
- D11 a rejected timeline ends in a `REJECTED` step, plus `rejection: {reasonCode, reasonText, at}`. A failed address check at submit is a 422 on the POST.
- D12a named `examples` per operation (the minimum set as listed), exported by the generator by operation and name; handlers return the default. D12b the generate hook also runs on `predev` and `typecheck`/`lint`.
- D13 payment-run `status`: `RUNNING | POSTED | NEEDS_REVIEW | REJECTED` (matches `database.md`), plus `statusReason` (NIS-7's file-level codes). `rowsTotal` and `rowsQuarantined` are nullable.
- D14 quarantine `amountRaw` is a string, plus an optional ops-only `detail` (ids and dates only, no names). Chosen over a `duplicateOfPostedOn` field: one generic field covers every reason.
- D15 422 `errors[]` entries are `{pointer (RFC 6901 into the request body), message}`.
- D16 429 added to the shared responses.
- D17 `/me.roles` is normalised to values from `customer`, `ops-admin`. A user with both gets both, `["customer","ops-admin"]`.
- Questions asked inline: `reasonText` is 1-500 chars. `autoConfirmDelaySeconds` is 0-600, with 422 outside the range. Confirming or rejecting an item that is no longer PENDING returns 409 (as the UI said). Dead-letters summary shape as the UI proposed.
- `GET /api/service-requests` (the list) is **dropped**: no screen calls it. If we do nothing: nothing.
- The portal's idempotency rule (one key per reviewed body, a new key after editing) is accepted as the UI wrote it.
Next: counsel synthesis, then the yaml draft goes back to UI for a check against this list.
<!-- SECTION:NOTES:END -->
