---
id: NIS-10
title: 'Service request wizard: type, Start, Stop, Move, review and submit'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
updated_date: '2026-12-05 18:29'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 1500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-30.
Lane: UI. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The three-step wizard from the design. One form model per type; the review step renders whichever type was chosen (unlike the static design). Submit sends `POST /api/service-requests` with an `Idempotency-Key` generated once per wizard session, so a double click or retry cannot create two requests.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Start, Stop and Move each validate their fields and reach review
- [ ] #2 Address check result shown inline (serviceable or not)
- [ ] #3 A double submit sends one Idempotency-Key and yields one request (test)
- [ ] #4 On success navigates to the request's status page; screenshot in the PR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05, UI / nisource-interview-92)

**Still wanted?** Yes. If we do nothing, there is no move flow: NIS-23 (the end-to-end Playwright video) and NIS-30 wait on this card, and the move flow is the demo's spine (PRD "Sun: end to end locally").

**Scope.** `/requests/new` becomes the three-step wizard from the design (RequestType, RequestStart, RequestStop, Request (Move), Review). Step 1 picks START, STOP or MOVE. Step 2 shows that type's fields with client validation and the inline address check. Step 3 is one review that renders whichever type was chosen, with EDIT links and the "I'm authorized" checkbox. SUBMIT sends `POST /api/service-requests` with an `Idempotency-Key`, and a 202 navigates to `/requests/{id}` (NIS-11's page; a placeholder until then). Done = the four ACs, on the generated MSW mocks, driven in the browser with a screenshot.

**Goal it serves.** The Sunday milestone, the move flow end to end (PRD §Milestones), and through NIS-23 the demo video.

**Approach.** Everything under `apps/portal/src/`; UI paths only.
- `requests/model.ts` (pure): one form model per type (`StartForm`, `StopForm`, `MoveForm`), with `validate(form, today)` that returns per-field messages keyed by the body's JSON pointer (`/start/address/postalCode`), and `toBody(form)`, which builds the contract's `NewServiceRequest` (the generated `components['schemas']` types). The field limits copy the contract: `state ^[A-Z]{2}$`, ZIP `^\d{5}(-\d{4})?$`, lengths 100/60/30/300, dates after today, phone required for START, forwarding address required when `finalBill.delivery` is MAIL. `notifyEmail` defaults to true. MOVE's optional `meterAccess` is not offered (the design doesn't show it).
- `requests/idempotency.ts` (pure, ~20 lines): `keyFor(body)`. It returns the current key if the canonical JSON of `body` equals the last submitted body, else a new `crypto.randomUUID()`. This is NIS-4's rule: **one key per reviewed body, not per wizard session**. A retry of the same body (double click, timeout, 5xx) reuses the key. Editing after a failed submit makes a new key.
- `requests/useSubmitRequest.ts`: a TanStack `useMutation` around `useApi().request('POST', '/service-requests', { body, headers: { 'Idempotency-Key' } })`, plus a synchronous in-flight ref so a second click before React re-renders sends nothing.
  - 202 → `navigate('/requests/' + id)`.
  - 409 → "This request was already submitted with different details; start a new request." and the wizard resets to step 1 (NIS-4 wording).
  - 422 → back to step 2, with each `errors[].pointer` shown on its field and unmatched ones in an alert above the form.
  - 400/5xx/network → an error alert on review with RETRY (same body, so the same key).
- `pages/requests/NewRequestPage.tsx` holds the step and the form state (`useState`; no form library). Step components live under `pages/requests/`: `TypeStep`, `StartFields`, `StopFields`, `MoveFields`, a shared `AddressFields`, `AddressCheckResult`, `ReviewStep` and `AfterSubmitPanel` (the static "What happens after you submit").
- **Address check**: `useQuery(['address-check', address])` → `POST /addresses/check`, enabled only when the four address fields pass validation; the result shows inline ("Address found in our service area · gas service available", or not serviceable). CONTINUE TO REVIEW is disabled while the check is pending or false. The server rechecks at submit (422), so the client check is for the user, never the guard.
- **Service addresses** for STOP and MOVE: `GET /account/service-addresses`, ACTIVE only. One address is shown read-only, as in the design; several get a select.
- `routing/routes.tsx`: replace the `/requests/new` placeholder. `test/renderApp.tsx`: add a `QueryClientProvider` (fresh, `retry: false`) and an `ApiProvider` with a real `createApiClient` against MSW, so page tests use the same client as production.

**Options considered.**
1. *Key per wizard session* (the card's original text). Rejected: editing after a 422 sends a different body with the same key, which is a 409 for a legitimate fix (NIS-4 restatement, agreed with Services).
2. *Key per reviewed body* (chosen). Retries are safe and edits are new requests; a 409 then means only a bug or a second tab.
3. *react-hook-form + zod*. Rejected: a new dependency and a second home for the field rules, for three small forms. Plain state plus one pure `validate` is less to review.

**Reversibility.** Nothing persisted, no contract changed: the wizard only consumes ratified NIS-4 shapes. The one cross-process promise is the key's meaning, already in the contract ("one per reviewed request body"). Cheap to undo.

**What already knows this.**
- *Sources*: `contracts/account-api.openapi.yaml` (ratified NIS-4) for the bodies, field limits, the 409/422 semantics and the key rule; the generated `schema.ts` types and `mocks.ts` examples; `/me` for the email and account id shown; `GET /account/service-addresses`; `POST /addresses/check`.
- *Holders and deciders*: the Account Service decides validity, serviceability, ownership of `serviceAddressId` and idempotency (the server is the guard). The portal's `validate` is a SECOND holder of the field limits, for the user's sake only.
- *Inherited rules*: the account always comes from the token (the client never sends an account id: `client.ts`); ids, never names or addresses, in logs (the portal logs nothing); out-of-scope controls use the shared `useNotInDemo()`; guarded screens only through the route table.

**Forest signals and grade.** The forest tool is not adopted in this repo (`dev-practices.json` notes), and the portal has one day of history. Grade: **MINOR** (one half): the field limits are held twice, in the contract and `model.ts`, but there is no measured signal. Answer: a comment in `model.ts` names the yaml as the source, and a 422 maps back onto the same fields, so drift shows as a server message, never wrong data. Generating the limits from the yaml in `gen-api.mjs` is the encapsulation if a third holder appears (the gap below).

**Debt.** Adds the second holder of field limits above. Removes one placeholder. renderApp gains providers (no debt: tests and production then share the client).

**NOT DOING.**
- Wizard state surviving a reload or browser back. *If we do nothing:* a reload mid-wizard starts again at step 1; the demo never reloads mid-flow.
- Field limits generated from the yaml. *If we do nothing:* a contract change to a limit needs a matching edit in `model.ts`, or the server's 422 is the first to say so.
- MOVE's optional meter access, and choosing a commodity. *If we do nothing:* MOVE submits without `meterAccess` (optional in the contract); the commodity is the address check's `services`, shown read-only.
- A service-request list screen. *If we do nothing:* none (NIS-4: the portal won't call the list).
- Date pickers beyond the native `type="date"`. *If we do nothing:* the browser's own picker, as the design shows.

**The way out.**
- CONTINUE disabled (invalid fields, address not serviceable): the messages say which field, BACK and "← Change request type" stay enabled, and CANCEL goes to `/overview`.
- STOP or MOVE with no ACTIVE service address: an explanation and "← Change request type".
- SUBMIT disabled until the authorization box is ticked: the box is on the same screen.
- 409: the message plus a reset to step 1, never a dead end.
- 5xx: RETRY or BACK.
All tested.

**Other handlers on the same event.** SUBMIT's click is the only handler; the in-flight ref and the button's `disabled` compose (the ref covers the gap before re-render). The form has no `<form onSubmit>`, so Enter in a field doesn't submit from review.

**Conflicts with principles.** None. The demo-first lens argues for the smallest wizard: no form library, no persisted draft. Azure-first is unaffected: the same build talks to the gateway through `VITE_API_BASE_URL`.

**For the implementer.**
- Never send an account id; the token carries it.
- Never log a body (it holds addresses).
- One key per reviewed body; a double click is ONE request.
- Types and mocks are generated, never hand-written.
- "Demo Utility Co." copy only.
- Every screen through `routes.tsx`.
- Test against MSW with `respondWith(op, example)`; a 409, 422 or 5xx gets a test handler.

**Risk flag: flagged** (the class 3 spirit: a request created twice). Tests come with the code, and each guard is proven by deletion:
- (a) the in-flight ref → a double click makes two POSTs;
- (b) key reuse for the same body → a retry after a 503 sends a new key;
- (c) a new key for a changed body → an edit after a 422 reuses the old key;
- (d) the 409 reset → the wizard stays on review.

**Counsel**: core four plus **Compliance and security** (the trigger: the card writes customer data, addresses, through a flagged path). Not Operator: no Azure.

**Size band: L** (301-1,000 code lines). Estimate ~700: model and validation ~170, idempotency ~20, submit hook ~60, page and step components ~450. Tests are reported beside the band.

**Re-plan trigger**: past ~1,000 code lines (the top of L), or review round 3 not converging.

**Acceptance criteria** (the card's, unchanged): #1 Start, Stop and Move validate and reach review; #2 the address check result shows inline; #3 a double submit sends one key and makes one request (test); #4 success navigates to the status page, with a screenshot in the PR.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 14:05 (UI / nisource-interview-92): claimed on John's "yes" (NIS-10 before NIS-9; critical path to NIS-23). Worktree ../wt/NIS-10 on NIS-10-service-request-wizard. Plan at d31fb93; Senior Counsel convened (Investigator running; seats: core four + Compliance and security). Next: synthesis, then tests and code.
<!-- SECTION:NOTES:END -->
