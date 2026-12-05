---
id: NIS-4
title: >-
  Account API contract: ratify the OpenAPI spec for customer, ops and internal
  endpoints
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 08:07'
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
