---
id: NIS-10
title: 'Service request wizard: type, Start, Stop, Move, review and submit'
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
updated_date: '2026-12-05 20:08'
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

The three-step wizard from the design. One form model per type; the review step renders whichever type was chosen (unlike the static design). Submit sends `POST /api/service-requests` with an `Idempotency-Key`, one per reviewed request body (NIS-4; pinned after an unknown outcome, per the counsel), so a double click or retry cannot create two requests.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Start, Stop and Move each validate their fields and reach review
- [x] #2 Address check result shown inline (serviceable or not)
- [x] #3 A double submit sends one Idempotency-Key and yields one request (test)
- [x] #4 On success navigates to the request's status page; screenshot in the PR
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

### Revised after counsel (2026-12-05)
The Senior Counsel synthesis in the notes adopts items 1-9 into this plan: finalReading; the key pinned after an unknown outcome (guard f); the native-submit guard (guard e); field limits generated by gen-api.mjs (a card instead if over ~40 lines); address-check and catch-all error states; key in a page-level useRef compared by JSON.stringify; the design's banner, stepper, Start lines and exact labels; the implementer lines; the notes to NIS-9, NIS-11 and NIS-14. Guard (d), the 409 reset, gets an ordinary test with no deletion proof. Estimate now ~800 code lines, still L. One VALUE split goes to John: the select for several service addresses (recommend keep).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 14:05 (UI / nisource-interview-92): claimed on John's "yes" (NIS-10 before NIS-9; critical path to NIS-23). Worktree ../wt/NIS-10 on NIS-10-service-request-wizard. Plan at d31fb93; Senior Counsel convened (Investigator running; seats: core four + Compliance and security). Next: synthesis, then tests and code.

## Senior Counsel — plan (2026-12-05)

The plan was read at d31fb93. The reports are in `docs/evidence/NIS-10/counsel/` and ride in the PR. The seats ran as their own agent types. The worktree was clean apart from the reports.

**Seats.**
- The core four.
- **Compliance and security**, because the card sends customer data (addresses, phone, notes) in a POST.
- Not Operator: no Azure.

**Facts (Investigator), and what each changed.**
- **STOP's required `finalReading` (REMOTE or ON_SITE, yaml:1046) was missing from the plan.** Without it every STOP request gets a 422. Four seats raised this independently.
- **The card description still said "key once per wizard session".** It is now fixed to match the plan.
- **The re-plan trigger** (~1,000 lines) is tighter than the rule (about 2x the band). It is kept as the point to stop and look.
- **The flag is not class 3.** card-review §1 lists only payments under class 3. The card stays flagged under CLAUDE.md's Testing list (idempotency, and writing customer data).
- **`respondWith` records neither headers nor call counts.** AC #3 needs a counting handler in the test.
- **The contract has no date rule beyond "in the future"**, and no timezone. The client uses "after today, local", and the server decides.
- **The mock's serviceability depends on the ZIP alone** (43215, 43054, 43023).

**Agreement.** Every seat agreed on these:
- this is the next card;
- the seams hold, with no account id sent and every path in UI's lane;
- one key per reviewed body is the right rule;
- no seat found a never-exempt failure.

**Splits.**
- **VALUE: the select for several ACTIVE service addresses.**
  - The Pragmatist would defer it (the seed has one address; saves ~25 lines).
  - The User advocate would keep it (~10 lines; it stops a customer stopping the wrong address).
  - Recommendation: keep it. With only the first address shown, a two-address account can never stop its second address, and the cost is small.
- **FACT: address-check timing** (Services checks this at NIS-14).
  - NIS-4 says "on blur, and again on Continue".
  - The plan checks when the address becomes valid, and the cached result covers Continue.
  - Recommendation: keep the plan's version, because the server checks again at submit.

**Slope.** Flat. Each addition fills a field, a state or a guard that the plan's own scope implies. The one structural change, the generated limits, removes a second holder rather than adding a mechanism.

**Recommendation: the plan plus these changes, ranked.**
1. **Add `finalReading`** to the model, `validate`, StopFields and the review, with a test that STOP's body has every field the contract requires. (pragmatist, user-advocate, architect, investigator)
2. **Pin the key after an unknown outcome** (network error, timeout, 5xx). Mint a new key only after a response proving nothing was created (400, 401, 403, 422, 429), or after a 202 or 409, both of which end the wizard. The server then settles an edit after an unknown outcome: the edited body is created under the same key, or it gets the 409 the plan already handles. This refines NIS-4's restatement; it is not a contract change. A guard, proven by deletion. (risk)
3. **Guard against a native form submit.** Either no `<form>`, or `<form noValidate onSubmit={preventDefault}>`. Enter must never put form data in the URL. Guard (e), with a test that `location.search` stays empty and nothing is sent, proven by deletion. (security)
4. **Generate the field limits.** `gen-api.mjs` writes the contract's schema constraints as a constant, and `validate` reads them. The three rules stated only in prose (forwarding address for MAIL, future dates, START's `meterAccess`) stay hand-written, each with a comment pointing at its yaml line. This replaces the MINOR's comment-only answer, because a MINOR is fixed or carded, never left as a recorded gap. If it costs more than ~40 lines, it gets a card instead. (architect)
5. **Errors.**
   - The address check shows "Checking…", the answer, or "We couldn't check this address" with RETRY. (user-advocate, architect)
   - On submit, one catch-all alert covers 400, 403 and 429. Its RETRY reuses the key only when the outcome is unknown.
   - After a 5xx or network error the alert says "We couldn't confirm your request went through. RETRY sends the same request safely." (user-advocate, pragmatist)
6. **Key state** goes in a `useRef` on `NewRequestPage`, dropped on 202 and on 409, and never at module level. The comparison is `JSON.stringify(toBody(form))`, with no canonicaliser: `toBody` fixes the key order. (architect, risk, pragmatist)
7. **Design items:**
   - the step-1 new-account banner;
   - the stepper;
   - on Start, "Service: Gas" and "billed to your existing account …";
   - "Email me" on all three types;
   - labels and button names exactly as in the design copy, so NIS-23 can find each field by role and label.
   (user-advocate)
8. **For the implementer:**
   - server strings and the user's notes render as plain text, never HTML;
   - form data never goes in a URL;
   - no `Math.random` fallback for the UUID;
   - no `console.log` of bodies, in tests either.
   (security, risk)
9. **Tell NIS-9 and NIS-11** that `renderApp` now carries a QueryClient and ApiProvider. **Tell NIS-14 (Services)** these, all flagged on their side:
   - an unknown `serviceAddressId` reads the same as another account's;
   - test key scoping per account, and `serviceAddressId` ownership;
   - outbox events and logs carry no address or phone.
   (security, risk, architect)

**Dropped.**
- The deletion proof for the 409 reset: it is user experience, not a guard, so an ordinary test covers it. (risk)
- Handling `Retry-After`. If we do nothing: one more 429 if the user retries too soon. (pragmatist)

**Mechanism.** A required contract field was missed by reading the design, not the schema. The cheapest fix is the AC #1 test that every type's `toBody` output passes the contract's `required` lists. With the generated schema constant (item 4) that test reads the yaml itself.

changed:
- kind: defect · else: tests · seat: investigator · STOP's required finalReading added (also pragmatist, user-advocate, architect)
- kind: risk · else: nobody · seat: counsel-risk · key pinned after an unknown outcome, so an edit after a 5xx cannot create a second request
- kind: risk · else: nobody · seat: counsel-security · native form submit guarded so Enter cannot put an address in the URL
- kind: scope-add · else: code review · seat: counsel-architect · field limits generated from the yaml instead of hand-copied
- kind: scope-add · else: user · seat: counsel-user-advocate · address-check pending and failed states, catch-all error alert, design banner, stepper and labels
- kind: wording · else: code review · seat: investigator · card description's key rule fixed to one key per reviewed body
became: nothing (the mechanism above is a test in this card)
counsel paid: yes: finalReading would have made every STOP a 422 in the demo; the pinned key and the no-<form> guard shipped as tested guards; generated limits removed a hand copy. Review then found a gap in the pin (pinned 409), fixed in round 1.

2026-12-05 14:40 (UI / nisource-interview-92): built at f85d6e0. (The 14:05 on my first note was a wrong time; it was 13:29.)
**Guards proven by deletion** (each in a copy, restored after; `npx vitest run src/pages/requests src/requests -t "guard (x)"`, Node 22.23):
- (a) delete `if (inFlight.current) return;` → "guard (a)" fails: `expected [ {…}, {…} ] to have a length of 1 but got 2`. The first version of this test PASSED with the guard deleted (fireEvent re-renders between clicks, so the disabled button hid the gap). Both clicks now go inside one act().
- (b) mint on every call (no reuse for the same body) → "guard (b)" fails (RETRY after a 503 sends a new key).
- (c) never mint for a changed body → "guard (c)" fails (an edit after a 422 reuses the key).
- (e) wrap the step in `<form>` → "guard (e)" fails.
- (f) delete the pin (`if (outcome === 'unknown') this.pinned = true;`) → "guard (f)" fails (an edit after a network error gets a new key).
- (d) the 409 reset: an ordinary test, per the counsel.
**Suites:** portal `npx vitest run`: 14 files, 126 tests passed. `tsc -b` clean; `npm run build` OK (contract lint plus gen).
**Driven** (throwaway Keycloak 26.8 on 127.0.0.1:17101, realm demo, PKCE client portal, user jordan; portal on ui.localhost:5184 with VITE_API_MOCKS=true): sign-in through Keycloak lands on /requests/new; Move, with the address read-only (42 Elm Street), dates typed, 118 Lakeview Drive checked inline ("Address found in our service area · gas service available"); the review matches the design; authorized; SUBMIT. Network: exactly ONE `POST /api/service-requests` [202], `idempotency-key: 77f40c53-f39d-4337-9e84-87ac47670382`, body `{"type":"MOVE","stop":{"serviceAddressId":"SA-0001","date":"2026-12-19"},"start":{"address":{"line1":"118 Lakeview Drive","city":"New Albany","state":"OH","postalCode":"43054"},"date":"2026-12-19"},"notifyEmail":true}`, with no account id. Navigated to /requests/SR-10482 (NIS-11's placeholder). Screenshots are in docs/evidence/NIS-10/.
**Size:** 696 code / 60 comment / 419 test (L, planned ~800).
**Deviations from the plan, both small:** CONTINUE TO REVIEW stays enabled and shows the reasons on click, rather than sitting disabled with no reason given (the plan's own way-out rule). Submit is a plain async call with an in-flight ref, not a useMutation (less code, same behaviour). The select for several service addresses is built (~15 lines), pending John's answer on the VALUE split.
Next: PR, then independent review.

## Review dispositions — round 1 (61531ae..f85d6e0)
Reviewer: the `reviewer` agent type (tools Read, Bash, Skill, SendMessage), sha f85d6e0 confirmed at the start and the end.
- F1 the PR conflicted with main (journal and knowledge base), so CI and CodeQL never ran: FIXED. Merged origin/main into the branch (1463f5f) with both sides kept; no force push. PR now MERGEABLE.
- F2 a 409 after an unknown outcome steered the customer to start a new request, so a duplicate was possible (CONFIRMED, DEFER): FIXED anyway, because it is cheap (~10 lines) and the card's own promise is "never two requests". On a 409 under a pinned key, the review says "Your earlier request went through…", SUBMIT is gone, and "Go to overview" is offered. New test guard (g); proven by deletion (`if (outcome === 'conflict' && wasPinned)` → `if (false)` gives "Unable to find an element with the text: /Your earlier request went through/"). Commit 57c458b.
- F3 a lowercase state ("oh") was refused although it is sent uppercased (CONFIRMED, DEFER): FIXED, one line in `checkString` plus a test. 57c458b.
- F4 the address check fires on every keystroke once the address is complete, with no debounce (PLAUSIBLE): GAP. If we do nothing: someone who fills city, state and ZIP before the street sends one check per character; a 429 shows "couldn't check" with RETRY. The design's field order fires about once.
- F5 nits: Edit and the back link stay live while submitting; update() clears every server error; the check runs for STOP with a leftover start address; the authorization box stays ticked across Edit; local versus New York "today": DROPPED (the reviewer's reasons: cosmetic, safe, or already in the plan). Guard (e)'s location assertion proved nothing in jsdom: test reworded, assertion removed (57c458b). The unreachable 200 and 201 in outcomeOf: removed (57c458b).
- CodeQL: not run on f85d6e0 (the conflict). It is read on the new head before merge.
- examined: all 14 changed files under apps/portal; api/client.ts; the contract's /service-requests, IdempotencyKey, Address and MeterAccess; the journal and knowledge-base diffs; the card's plan and counsel synthesis; code-review.md, card-review.md, nis-implement §3. Re-proved guards (a) and (f) by deletion. vitest 126/126 under Node 22.23, tsc clean. Not read: the counsel reports, the PNGs.
Suites after the fixes: 14 files, 128 tests passed; tsc clean. Round 2 reviews 1463f5f's merge plus 57c458b.

## Review dispositions — round 2 (f85d6e0..57c458b)
Reviewer: `reviewer` agent type, sha 57c458b confirmed at the start and the end. Verdict: no FIX NOW; the findings converge. It re-proved guard (g) and the lowercase-state fix by deletion. vitest 128/128, tsc clean.
- R2-1 after a pinned 409 the wizard still looks open (Back and Edit work; the alert shows on every step; review has no SUBMIT) (CONFIRMED, DEFER): GAP. If we do nothing: after this rare 409, a customer who goes back finds a review page with no SUBMIT button. "Go to overview" stays on screen; no second request is possible.
- R2-2 a sign-in redirect (a second 401 on RETRY) unmounts the wizard and drops the pinned key (PLAUSIBLE, DEFER): GAP. If we do nothing: a lost response, then an expired session, then a failed renewal can make one duplicate service request, which ops rejects. Not a payment. NIS-38 (portal auth hardening) is the natural place if it ever matters.
- R2-3 the guard (e) comment sits above guard (g)'s test: DROPPED (misleads no one; it will be moved alongside other work).
- R2-4 `toUpperCase` turns "ß" into "SS", which passes the state pattern: DROPPED (negligible; the server refuses it).
- R2-5 the journal is missing a blank line before the NIS-6 heading (main's): DROPPED.
- Re-drive after the round-1 FIXes (Chrome, throwaway Keycloak, mocks): a lowercase "oh" was accepted and shown as OH; Enter in the start-date field sent nothing and the URL stayed /requests/new; a real double click on SUBMIT REQUEST sent exactly ONE `POST /api/service-requests` [202] and navigated to /requests/SR-10482.
- CodeQL: no open alerts on refs/pull/11/merge (java-kotlin and javascript-typescript, 0 results). CI: all checks green on 57c458b.
- examined: the reviewer's list: reviewer.md, code-review.md, card-review.md, the card; NewRequestPage.tsx 75-200, its test 160-200, idempotency.ts, model.ts, model.test.ts, AddressFields.tsx 30-75, api/client.ts, the contract's 409; the remerge-diff of 1463f5f; three mutation probes in a scratch clone.

## Closing note (2026-12-05, UI / nisource-interview-92)
**Shipped** (PR #11, squash 196fca3):
- **The wizard on /requests/new**, from the design: request type (with the new-account banner), then details, then review and submit, with the stepper and the "What happens after you submit" panel.
  - Start: address with the inline check, start date, "Service: Gas", meter phone and notes, "billed to your existing account".
  - Stop: service address (read-only, or a select when several are ACTIVE), stop date, final bill MAIL or EMAIL with a forwarding address, final reading.
  - Move: current address and stop date, the new address with its check, and a start date.
  - "Email me" on all three.
- **Idempotency:** one key per reviewed body, pinned after an unknown outcome. A 409 under a pinned key says the earlier request went through.
- **Errors and guards:** an in-flight ref; no `<form>`; a 422 maps onto its fields; 5xx and network errors give RETRY with the same key; 400, 403 and 429 get a catch-all alert.
- **gen-api** writes `schemas.ts`, so validation reads the contract's limits.
- **renderApp** carries a QueryClient and the real ApiProvider, for NIS-9 and NIS-11.

**ACs:** #1 Start, Stop and Move validate and reach review (model tests plus three flows). #2 the inline check with checking, found, not served and failed-with-RETRY states. #3 a double submit makes one request with one key (guard a, proven by deletion; driven with a real double click: one POST). #4 a 202 navigates to /requests/{id}; screenshots in the PR.

**Size:** planned L (~800) → actual 709 code / 64 comment / 439 test (prose and evidence reported separately).

**Review:** round 1 had one FIX NOW (merge conflict), plus 2 cheap DEFERs fixed. Round 2 was clean. Recorded GAPs: no debounce on the address check; the wizard looks open after a pinned 409; a sign-in redirect drops the pinned key. CI and CodeQL green; 0 alerts.

**Checks:** CI (services, portal, tools) and CodeQL (java-kotlin, javascript-typescript) green on 57c458b; local `npx vitest run` 128/128 under Node 22.23.

**Still open:**
- John's answer on the counsel VALUE split (the select for several service addresses). It is built; if he says drop, it is a ~15-line removal.
- The live check with the seeded users stays with NIS-9 (NIS-21 is building).
- NIS-14 (Services) carries three notes from this card's counsel.

**Cleaned up:** the worktree and branch are removed; the throwaway Keycloak (`nis10-keycloak-throwaway`) and the dev server are stopped.

2026-12-05 14:08 John decided the counsel VALUE split, answering "Should the Stop and Move screens keep the picker for accounts with more than one active service address?": "yes". The select stays as merged.

2026-12-05 15:09 (read from `date`) time correction: the note headed "14:40" was written at 13:47 (commit 3e8d32e), and the one headed "14:08" (John's word on the select) at 15:08 (f362b96). Both times were guessed, not read. The commit times are the record.
<!-- SECTION:NOTES:END -->
