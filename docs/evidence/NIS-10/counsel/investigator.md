# NIS-10 counsel: Investigator (2026-12-05)

Material: the NIS-10 (service request wizard) plan at `d31fb93`. Code checked at worktree base `61531ae`,
which is on origin/main. Since then main (`e38b7e8`) has added NIS-6 (the database schema) and board
notes, and changed no `apps/portal`, `contracts/` or `docs/contracts/account-api.md` files.
`git diff --stat 61531ae origin/main -- apps/portal contracts docs/contracts` shows only `database.md`.
The contract is `contracts/account-api.openapi.yaml` (cited as `yaml:<line>`).

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Field limits: state `^[A-Z]{2}$`, ZIP `^\d{5}(-\d{4})?$`, lengths 100/60/30/300 | CONFIRMED | yaml:848-852 (line1 and line2 max 100, city 60), 1026-1027 (phone 30, notes 300) |
| 2 | Phone required for START | CONFIRMED | `NewStartRequest` requires `meterAccess` (yaml:1038), and `MeterAccess` requires `phone` (1024). So `toBody` for START must always include `meterAccess` |
| 3 | Forwarding address required when `finalBill.delivery` is MAIL | CONFIRMED | yaml:1018 (description only, enforced by a 422, not by the schema) |
| 4 | Dates "after today" | UNCHECKABLE as a rule | The contract has no date rule in the schema. Its only wording is the 422 example "must be in the future" (yaml:336). It does not say which timezone "today" is in, sets no maximum, and has no rule relating a MOVE's stop date to its start date. Services (NIS-14, which has no plan yet) or the NIS-4 owner could settle it |
| 5 | `notifyEmail` optional, default true | CONFIRMED | yaml:1031-1034; NIS-4 D8 |
| 6 | MOVE's `meterAccess` is optional | CONFIRMED | yaml:1055 requires only `[type, stop, start]` |
| 7 | Key rule: "one per reviewed request body"; same key and body gives the original 202, a different body gives 409 | CONFIRMED | yaml:262-265, 666; account-api.md:36-38; NIS-4 card line 161 |
| 8 | Card description: "Idempotency-Key generated once per wizard session" | STALE | The card's own Description still says this. The plan and NIS-4 line 161 replace it with "one key per reviewed body" |
| 9 | 409 wording "...already submitted with different details; start a new request" | CONFIRMED | NIS-4 card line 161. The contract's 409 `detail` is shorter (yaml:321) |
| 10 | 422 `errors[].pointer` is an RFC 6901 pointer into the body | CONFIRMED | yaml:841; the example pointers `/start/address/postalCode` and `/start/date` (335-336) |
| 11 | Not serviceable is a 200 with `serviceable:false` | CONFIRMED | yaml:228. `/addresses/check` can also return 422 (yaml:252); the plan does not say how it handles that |
| 12 | `useApi().request('POST', path, {body, headers})` exists | CONFIRMED | `src/api/client.ts` `RequestOptions {body, headers}`. On a 401 it renews and re-sends the same options, so the same key goes again |
| 13 | TanStack Query present; renderApp lacks QueryClient and ApiProvider | CONFIRMED | `package.json` has `@tanstack/react-query ^5.108.4`. `main.tsx` wraps the app in `QueryClientProvider` and `ApiProvider`; `test/renderApp.tsx` has neither |
| 14 | `/requests/new` is a placeholder; `/requests/:id` belongs to NIS-11 | CONFIRMED | `routing/routes.tsx:35-36` |
| 15 | `useNotInDemo()` exists | CONFIRMED | `feedback/NotInDemo.tsx:30` |
| 16 | Tests use `respondWith(op, example)` | CONFIRMED with a limit | `mocks.ts:1349` `respondWith(op, name)`. It serves a fixed body and does not record headers or count calls, so AC #3 needs its own handler. `createServiceRequest` examples exist for 400, 401, 403, 409, 422, 429 and default (202, `id: SR-10482`). There is no 5xx example: the contract has no 5xx |
| 17 | `gen-api.mjs` generates the types and mocks | CONFIRMED | `package.json` scripts; account-api.md:80-86. The output is gitignored (`.gitignore:35`) |
| 18 | Design screens "RequestType, RequestStart, RequestStop, Request (Move), Review" | CONFIRMED; one file name differs | The Move file is `Request.dc.html`. Design fields: Start has address, date, read-only "Service: Gas", phone and notes. Stop has its address, date, final-bill radio (MAIL/EMAIL), forwarding address, and **final-reading radio (Read it remotely / Someone will be there)**. Move has the stop address, stop date, new address, start date and an "Email me" checkbox. No screen has a `line2` field. Review shows Account, Type, the stop and start parts, Updates and "I'm authorized" |
| 19 | One ACTIVE service address shown read-only | CONFIRMED for the seed | The mock CIS seed on origin/main gives account 0000-1234-56 only SA-0001 (42 Elm Street, 43215). Serviceable areas are ZIPs 43215, 43054 and 43023 only, keyed by postal code alone |
| 20 | PRD "Sun: end to end locally" milestone | CONFIRMED | prd.md:103 |
| 21 | Counsel: core four plus Compliance and security, not Operator | CONFIRMED against the triggers | counsel.md:30-31 |
| 22 | Size band L is 301-1,000 | CONFIRMED | card-plan.md:75 |
| 23 | Re-plan trigger "past ~1,000 code lines" | DIFFERS from the rule | card-plan.md:78 and CLAUDE.md set the trigger at about 2x the band. The plan's trigger is tighter |
| 24 | Flagged "class 3 spirit" | FACT | card-review.md §1 defines class 3 as payments only, and no portal path is in the flagged table. CLAUDE.md's Testing list does flag "payment posting and idempotency" and "anything that writes customer data" |
| 25 | Forest tool not adopted | CONFIRMED | `dev-practices.json` notes: "forest and review-card are not adopted yet" |
| 26 | NIS-10 depends only on NIS-8, which is Done; it blocks NIS-23 and NIS-30 | CONFIRMED | NIS-8 is Done. NIS-23 and NIS-30 list NIS-10 in `dependencies` |

## What the plan leaves out

- **STOP's `finalReading`** (REMOTE or ON_SITE) is required by the contract (yaml:1046, 1028-1030) and
  shown in the design. The plan's model, validation and NOT DOING lists never name it.
- **Responses the plan does not map:** 429 (with `Retry-After`, yaml:726-730), 401 after a failed renew
  (the client already redirects to sign-in), 403, and a 422 from `/addresses/check`. The plan maps
  only 202, 409, 422, 400, 5xx and network errors.
- **Address-check timing:** NIS-4 says the check runs "when the address fields are complete (on blur)
  and again on Continue" (card line 151). The plan runs it whenever the four fields pass validation,
  with no re-check on Continue.
- **A body whose outcome is unknown, then edited:** under the contract, if body A got a timeout or 5xx
  and the user edits it to body B, B gets a new key. Both A and B can then exist on the server. The
  contract offers no endpoint to look A up (account-api.md:62 "no request-list endpoint").
- **How "same body" is compared:** the server stores `payload jsonb` and `idempotency_key`, with
  `(account_id, idempotency_key)` unique (database.md:64 on origin/main). No card says how bodies are
  compared, and NIS-14 has no plan yet. The client's canonical-JSON comparison is a separate, second
  holder of that sameness rule.
- **`crypto.randomUUID()`** works only in secure contexts (HTTPS, localhost). That comes from MDN's
  "Crypto: randomUUID()" page, not fetched today, so UNCHECKABLE here. The dev server binds 127.0.0.1;
  the Azure host's scheme is NIS-25's.
- **Address in the query cache key** (`['address-check', address]`): `main.tsx` clears the query cache
  on sign-out (`clearingCacheOnSignOut`, `useSession.ts:65-71`). The plan does not mention this.
- `main.tsx` renders under `StrictMode`, which runs renders and effects twice in dev. The plan's
  in-flight ref and key state live in components.
- **Other holders of this concept:** the contract (decides), the Account Service (NIS-14, guards, not
  started), the mock CIS `serviceable_area` (decides serviceability by ZIP), and NIS-11 (reads
  `details` after the redirect). NIS-23 (the Playwright video) will drive these screens, and its card
  names no selectors.
- **Files that other open cards also touch:** `routing/routes.tsx` (NIS-9, NIS-11, NIS-12 and NIS-13
  each replace a placeholder there), `test/renderApp.tsx` (shared by every portal test, and NIS-9 and
  NIS-11 will need the same providers), and `api/client.ts` (NIS-38, single-flight renewal). The forest
  tool is not adopted, so no tool measured this overlap.
