---
id: NIS-4
title: >-
  Account API contract: ratify the OpenAPI spec for customer, ops and internal
  endpoints
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 17:06'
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
- [x] #1 contracts/account-api.openapi.yaml validates (redocly or spectral lint in CI)
- [x] #2 The UI lane has restated the contract on this card in its own words and every difference is resolved
- [x] #3 Counsel convened; synthesis and John's decision on the card
- [x] #4 Portal types and MSW handlers are generated from the spec by a script, not hand-written
- [x] #5 docs/contracts/account-api.md marked RATIFIED and points at the yaml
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

## Senior Counsel — plan (2026-12-05)

**Seats:** Investigator, then the core four, plus Compliance and security (trigger: auth, roles, tokens, internal exposure, customer data in responses). All were the dedicated agent types. Inputs: the card at 05b3b80. Reports: `docs/evidence/NIS-4/counsel/` (in the PR). Extra fact check: Microsoft Learn "API import restrictions" (page dated 2025-09-26).

**Facts that changed something:**
- APIM imports OpenAPI 3.1 as **import-only, not feature-compatible** ("for full fidelity, use 2.0 or 3.0.x"). It **ignores `security` and `securitySchemes` entirely**, drops unknown extensions, and cannot follow external `$ref`.
- `architecture.md` §5 says the account comes from the token's "subject"; the draft and NIS-21 say claim `account_id` (a conflicting holder).
- NIS-15 AC3 already requires contract tests (the plan's NOT DOING line was wrong).
- No `.github/` exists yet, so AC #1 ("lint in CI") cannot be checked until NIS-3 (CI) runs the build.
- No endpoint serves name and email (they exist only in `cis.customer_account`).
- NIS-19 (Payment Processor) calls the batch API but does not depend on NIS-4.
- `database.md` activity columns are display strings, which contradicts D4.

**Agreement:** right card, right lane, frame holds. Every seat accepts the customer and ops authorization rules (account from the token, 404 cross-account, 403 without the claim, per-account keys, `ops-admin`). Two files is right. Fix `architecture.md` §5 in this PR.

**Splits:**
- Example set: the Pragmatist would trim the named examples (drop empty lists; 404/409/429 written once) to save about 200 lines; the UI asked for a minimum set (D12a). **VALUE, mine:** trim the empty-list examples only; keep the rest of D12a. UI to be told.
- Ratify only after John answers NIS-6's balance rule (User advocate) vs not blocking (Pragmatist). **VALUE:** I recommend not blocking. The contract says `amountDue` is the balance as `database.md` defines it, with the design's $128.47 as the example; the rule is NIS-6's.
- OpenAPI version: the card says 3.1; the Architect asked to check APIM. **FACT, checked:** 3.0.3 gets full fidelity. Recommend 3.0.3 (`nullable: true`); this changes the card's description, so it needs John's word.

**Never-exempt findings, for John (fix in this card, or card at high):**
- **Class 2 (Security):** internal endpoints had no caller identity. A user token from the same Keycloak issuer could read any account via `/internal/accounts/{id}`, and the Mock CIS may need external ingress in Azure. Fix: a separate audience per spec file, a required service role on internal (`cis.internal`), and the rule "a user token on `/internal/**` → 403; a service token on `/api/**` → 403", tested in NIS-15/16/17 with guards proven by deletion.
- **Class 2 (Security, Architect):** the account claim is admin-set and never editable by the user. Its NAME comes from configuration (default `account_id`); the Entra fallback maps `oid` server-side, never a client value. Notes on NIS-21 and NIS-26.
- **Class 3 (Risk):** the batch API lacked the rules that stop a row being lost or misread. Fix: exactly one result per row keyed by `paymentId`, with `POSTED | DUPLICATE | ACCOUNT_NOT_FOUND`. A DUPLICATE carries the original posting's `runId` and `postedOn`, so a retry of the processor's own batch is recognisable. The same id with a different amount is still DUPLICATE and the ledger is never updated. Over 500 rows → 422 for the whole batch; a 5xx is safe to resend. NIS-4 is added to NIS-19's dependencies.

**Also folded in (no split):** `servers: [{url: /api}]`, relative. The internal file `$ref`s the public components. The quarantine `reasonCode` is an enum from `payment-file.md`. Calendar dates use `format: date`. `correlationId` is the W3C trace id (the UI picks its display form). Work-queue rows echo the resolved stop address. `/me` name/givenName/email come from token claims (realm and seed must match), and a new `GET /internal/accounts/{id}/contact` serves the Notification Worker. The Problem `detail` and `errors[].message` never echo submitted values. Lint rule: every public operation declares `x-required-role` (kept: 3.0.3 cannot list roles, and APIM ignores security anyway). The generator reads the public file by explicit path. `architecture.md` §8 lists the new file.

**Carried to other cards:** NIS-5 (status enum, reason codes, `finalReading`). NIS-6 (activity columns hold data, not copy). NIS-7 (`RUNNING`). NIS-3 (portal job also on `contracts/**`). NIS-21/26 (claim). NIS-27 (prefix routing: `/api/ops/**` → Mock CIS, the rest → Account Service; `ops-admin` check in policy, since import drops security). `lanes.md` (Platform's): one line adding the internal file.

**For John, not this card:** Risk notes `events.md` puts addresses and a phone number in `service-request.requested.v1`, while class 4 lists addresses "into events". To settle on NIS-5.

**Slope:** flat. Every addition is a screen field or a closed failure path; nothing speculative.

**Recommendation:** proceed with the fixes above in this card.
**Size:** the Pragmatist's estimate is 1,300-1,750 counted lines with the examples (the Architect's about L). This is over the 1,000-line gate, so the band needs John's word: up to about 1,800, with the re-plan trigger at about 2,200 or review round 3.

**Dropped:** Java stubs from the spec (NIS-5/NIS-15's job). Three files by backend (prefix routing does it). `duplicateOfPostedOn` (covered by the DUPLICATE result's `postedOn` and the quarantine `detail`). Splitting the generator out pre-emptively (only if review on it passes round 2).

**Mechanism:** none new; the restatement and counsel caught these as designed.

changed: version 3.0.3; internal audience and role; batch outcome rules; claim name configurable; /me from claims plus an internal contact endpoint; NIS-19 dependency
became: band L→up to ~1,800 (pending John)
counsel paid: yes (two class-2 gaps and one class-3 gap found before the yaml)

2026-12-05 NIS-3 merged (f994094): ci.yml's `portal` job runs on every PR (no path filter) and runs `npm run build`. So redocly lint in `prebuild` runs in CI, AC #1 is checkable on this card, and the counsel's NIS-3 carry ("portal job also on contracts/**") is moot. Worktree fast-forwarded to f994094. Waiting on John: fixing the class-2/3 gaps in this card, OpenAPI 3.0.3, the size band (~1,800), and ratifying without NIS-6's balance answer.

## John's decision on the counsel (2026-12-05)
John, verbatim, to the four questions: "1. yes 2. yes 3. yes 4. yes". Meaning:
1. The class-2 and class-3 gaps are fixed in this card.
2. OpenAPI 3.0.3, not 3.1 (the card description's "3.1" is superseded).
3. Size band up to ~1,800 counted lines; re-plan trigger ~2,200 or review round 4.
4. Ratify without waiting for NIS-6's balance rule.
Building now.

2026-12-05 Build: PR #6 opened (head 7e97454); review round 1 running.
- Lint is clean (0 errors, 0 warnings); 7 tests pass; the build passes (generated mocks type-check).
- Guards proven by deletion (each restored): dropping x-required-role fails lint (rule/operation-required-role); dropping root security fails lint (security-defined); an /internal path in the public spec fails gen-api.test.mjs.
- Size: 1,547 code lines (band ~1,800).
- UI (nisource-interview-2d) checked the yaml at 4a9b3b2 against its restatement: "no mismatches". It asked which example the default mock serves. Answer: the first-listed 2xx example, now documented and pinned by a test (7e97454).
- Platform (nisource-interview-f4) agreed the lanes.md Services-row edit (in the PR) and put pointers on NIS-21, NIS-26 and NIS-27.
- NIS-16 ACs updated (ledger balance, batch results, caller identity).

## Review dispositions — round 1 (f994094..7e97454)
- F1 In-file duplicate payment ids read as the caller's own resend (class 3, CONFIRMED): FIXED in 6ab072c. The caller removes repeats within the whole file before batching and quarantines each as DUPLICATE_PAYMENT_ID, so a DUPLICATE naming its own run can only be a resend. The same id twice in one request is now 422. The explainer matches. A note goes on NIS-19.
- F2 The batch accepts zero and negative amounts: CARDED as NIS-16 AC (a non-positive amount is a malformed row → 422). If we do nothing at contract level, NIS-16 still enforces it.
- F3 Lint severity for invalid examples is a warning: GAP. If we do nothing, example drift on a later contract card shows only as a warning (0 today).
- F4 The generator skips silently under a symlinked path: GAP. If we do nothing, a worktree reached via a symlink uses stale mocks; this project uses real paths and CI does too.
- F5 Explainer vs code on the default mock: GAP. If we do nothing, the wording differs only when an example named `default` is not listed first; none is today, and a test pins getMe and checkAddress.
- F6 A `default:` response or an example-name collision in the generator: GAP. If we do nothing, a future spec change fails loudly (RangeError), not silently.
- F7 traceparent is declared on 2xx only: GAP. If we do nothing, an error response may omit the support reference; NIS-22 (observability) sets it on every response.
- F8 `x-required-role: any` on getMe: GAP. If we do nothing, an APIM mapping could let a service token reach /me, which carries no customer data; services check the audience.
- F9 Unknown vs another account's serviceAddressId may give different 422s: CARDED as NIS-15 AC (the same 422 for both; no existence oracle).
- F10 Card record says "round 4" vs counsel's "round 3": DROPPED (reviewer's reason: not in the diff; rounds past 3 need John anyway). Correction: the re-plan trigger is review round 3, as the counsel wrote.
- Routed (inner review 3 and 4): amountDue vs database.md, and API fields without columns. These are NIS-6's (Data); its restatement (223271d) and Data's answers reconcile them.
- Also in 6ab072c, not findings: alignment with NIS-6's answers (Data, 2026-12-05). `original.runId` is nullable. The run ids are opaque uuids. Examples use the pinned payment and statement ids. `paymentId` is dropped from quarantined rows (no column; the UI never asked for it). `postedOn` is the America/New_York business day.
- CodeQL: no open alerts on refs/pull/6/merge (both analyses present, 0 results). Dependabot: 0.
- examined: the reviewer's list, verbatim: "Files read in full: contracts/account-api.openapi.yaml, contracts/cis-internal.openapi.yaml, contracts/redocly.yaml, apps/portal/scripts/gen-api.mjs, apps/portal/scripts/gen-api.test.mjs, docs/contracts/account-api.md, docs/evidence/NIS-4/counsel/security.md, the card (worktree and origin/main copies), docs/process/shared/code-review.md, docs/process/card-review.md, .claude/skills/nis-implement/SKILL.md §3. Diffs read: apps/portal/package.json, .gitignore, architecture.md, docs/contracts/README.md, lanes.md, journal.md, knowledge-base.md. Grepped: payment-file.md, database.md, events.md, NIS-6/7/16/19 cards. Commands: gh pr view 6 (head sha start/end), git diff --stat; scratch clone npm ci, npm test, npm run build, lint:api with planted bad examples, the generator via a symlinked path; gh pr checks 6, gh run view (CI log); gh api CodeQL alerts and analyses, Dependabot alerts; /code-review high."

## Review dispositions — round 2 (7e97454..6ab072c)
Clean round: no FIX NOW. F1 from round 1 verified FIXED. No FIXED this round, so no round 3.
- R2-F1 A valid later repeat is quarantined as "already posted" when the first occurrence was itself quarantined: CARDED as an NIS-19 AC (dedupe only against the first occurrence actually sent; in-file repeats get a detail with no posted date).
- R2-F2 No outcome is defined for the rows of a batch the CIS rejects with 422: CARDED as an NIS-19 AC (on any 422 every row of the chunk gets an outcome and the run ends NEEDS_REVIEW or REJECTED; counts still add up).
- R2-F3 The new 422 line lacks "nothing is posted": GAP. If we do nothing, NIS-16 AC #7 already requires "with nothing posted".
- R2-F4 runId is opaque but a uuid column: CARDED as an NIS-16 AC (a non-uuid runId in a batch is 422, a non-uuid path id is 404, never 500).
- R2-F5 paymentId dropped from QuarantinedRow: GAP. If we do nothing, ops sees the row number, account and amount but not the bank id; bank reconciliation is not in the demo.
- R2-F6 events.md still shows a RUN- run id: ROUTED to NIS-5 (event contracts, Services: mine next), whose fixtures set the shape.
- R2-F7 The business-day postedOn is defined only on Payment: CARDED as an NIS-16 AC (every postedOn is the America/New_York date).
- R2-F8 The detail example embeds a nullable run id: DROPPED (reviewer: ops-only free text, an example not a format).
- O1 CI `tools` job red on 6ab072c ("FAIL stale race: only 5 of 6 survive", tools/board/test-card-lock.sh): out of range (no tools/ or .github/ change), passed on 7e97454. Failed job re-run; Platform told.
- CodeQL: 0 open alerts on refs/pull/6/merge (both analyses, 0 results).
- examined: the reviewer's list, verbatim: "the full range diff; contracts/cis-internal.openapi.yaml 135-270 (batch operation and schemas in full); contracts/account-api.openapi.yaml quarantine operation (580-600), runId sites, QuarantinedRow schema; docs/contracts/account-api.md (diff); docs/contracts/events.md:78-92; payment-file.md and database.md (grep duplicate, run_id); .claude/agents/reviewer.md; docs/process/shared/code-review.md and docs/process/card-review.md; the NIS-4 card (plan, UI restatement, round 1 dispositions); NIS-16, NIS-6, NIS-5 cards (grep); NIS-19 board commit 1b880a9. Commands: gh pr view 6 --json headRefOid; git diff --stat / git diff on the range; scratch clone at 6ab072c npm ci, npm test, npm run lint:api, npm run build; stale-id grep; gh api code-scanning alerts and analyses; gh pr checks 6, gh run list, gh run view --log-failed; /code-review high <range>."

## Done (2026-12-05): PR #6 squash-merged as 6c7afe9
Shipped:
- contracts/account-api.openapi.yaml: OpenAPI 3.0.3, 17 operations, the gateway and APIM file.
- contracts/cis-internal.openapi.yaml: internal, never published; caller identity cis-internal + cis.internal; the batch rules for class 3.
- contracts/redocly.yaml: lint, with x-required-role required, run in prebuild and so in CI.
- apps/portal/scripts/gen-api.mjs: openapi-typescript types and example-driven MSW mocks, gitignored, generated on dev, build, test and typecheck.
- docs/contracts/account-api.md RATIFIED; architecture §5/§8 and lanes.md (Platform agreed) updated.
Checks: CI green at 6ab072c (services, portal, tools after one re-run of the NIS-36 flake, both CodeQL analyses); CodeQL 0 open alerts; Dependabot 0.
Size: planned L (band raised to ~1,800 by John) -> actual 1,551 code / 24 comment / 55 test / prose excluded.
Review: 2 rounds. Round 1: F1 FIX NOW (class 3) fixed, 9 deferred (NIS-15/16/19 ACs or gaps). Round 2 clean.
Carried: NIS-5 (status enum, reason codes, finalReading ON_SITE, uuid run ids in events.md, the class-4 question on addresses in events); NIS-6 restated (Data reconciling).
<!-- SECTION:NOTES:END -->
