# NIS-12 counsel: Investigator (facts only)

Material: the NIS-12 plan at 6ed533a. Checked against worktree `wt/NIS-12` (main at ea0ca91) and the board on the root checkout. 2026-12-05.

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | `/ops/work-queue` is a placeholder in the ops section | CONFIRMED | `routes.tsx:49` `<PlaceholderPage title="Service request work queue" card="NIS-12" />` in section `ops`, access `ops-admin` |
| 2 | GET /ops/work-queue has `status` (default PENDING) and `limit`, oldest first | CONFIRMED | yaml l.368-389. `limit`: min 1, max 50, **default 20** (l.656) |
| 3 | Confirm/reject return 404 and 409 AlreadyDecided | CONFIRMED | yaml l.417-500: 401, 403, 404, 409 on both; reject also 422. AlreadyDecided detail: "This request was already confirmed or rejected." (l.710). No Idempotency-Key on either |
| 4 | `RejectDecision.reasonText` is required, 1-500, "Customer-facing" | CONFIRMED | yaml l.1161-1166 |
| 5 | GET/PUT /ops/settings; PUT replaces; delay 0-600 | CONFIRMED | yaml l.501-546 ("Replace the auto-confirm settings"), `OpsSettings` both fields required, `autoConfirmDelaySeconds` min 0 max 600 (l.1168-1172). PUT also has 422 |
| 6 | Code-to-text map is in the rejected schema's `allOf` if/then consts | CONFIRMED, with location | The top-level `allOf` is the envelope `$ref`; the four if/then pairs are at `properties.data.allOf`. The same texts are also in `properties.data.properties.reasonText.enum` |
| 7 | Four reason codes and four sentences | CONFIRMED | yaml `RejectReasonCode` enum: ADDRESS_NOT_SERVICEABLE, DATE_UNAVAILABLE, ACCOUNT_ISSUE, OTHER (l.815-817); `Enums.java:22-26` |
| 8 | Holders: the event schema and contracts-java `RejectReasonCode` | CONFIRMED, incomplete | The schema's own description and `docs/contracts/events.md:41` name **contracts-java `RejectReasonCode`** as the home. Other copies: the yaml (codes only; one text in examples l.468, 491, 794) and two fixtures. See "Left out" |
| 9 | gen-api reads only the public yaml today; output is gitignored and regenerated | CONFIRMED | `gen-api.mjs` header and `SPEC_PATH`; `.gitignore` `apps/portal/src/api/generated/`; `pre{dev,build,test,typecheck}` run `gen:api` |
| 10 | `schemas.ts` carries the contract limits | CONFIRMED | `renderSchemas` writes `components.schemas` verbatim |
| 11 | `useApi()` as in `requests/queries.ts` | CONFIRMED | `requests/queries.ts:2,22`. `POLL_MS = 3000` already exists there |
| 12 | QueryPanel has `notFound` and the refresh-failed notice | CONFIRMED | `pages/shared/panels.tsx` (NIS-11, NIS-44). Fixed copy reads "your <what>" ("We couldn't load your {what}.") |
| 13 | Guard test keys on "arrives with NIS-12" | STALE in detail | `guard.test.tsx:18,61` match `/arrives with NIS-1[23]/`, shared with the NIS-13 placeholder (`/ops/payment-files`). l.61 asserts every ops route shows that text, so it fails for `/ops/work-queue` once it is a real page |
| 14 | Times in Eastern | CONFIRMED | `display.ts:15` `DISPLAY_TIME_ZONE = 'America/New_York'`; `formatInstant` etc. |
| 15 | A request with no handler fails the test | CONFIRMED | `test/setup.ts`: `server.listen({ onUnhandledFrame: 'error' })` |
| 16 | NIS-17 not built; NIS-30 blocked on NIS-12; ops landing is NIS-13's | CONFIRMED | Board: NIS-17 status Services (not started); NIS-30 deps include NIS-12 and NIS-13; NIS-13 status UI |
| 17 | NIS-17 stores clerk reasonText for ops only, never in the event | CONFIRMED | NIS-17 AC #6 and #9 (`ServiceRequestRejected.of(code)`) |
| 18 | PRD "Mock CIS work-queue console", architecture "Ops clerk (or auto-confirm)" | CONFIRMED | `prd.md:46-47`; `architecture.md:45` |
| 19 | Refresh every 3 s | CONFIRMED as card text | Card description only; PRD and architecture name no interval for ops |
| 20 | `tools/forest` not adopted | CONFIRMED | `ls tools/forest`: No such file or directory |
| 21 | Counsel on an L card | CONFIRMED | `counsel.md` "every card planned M or larger". The card description still says "Counsel: no" |
| 22 | Size band L = 301-1,000 | CONFIRMED | `shared/card-plan.md:75` |

## Left out (facts only)

- **No mutation pattern exists in the portal.** `grep -rn useMutation apps/portal/src`: no hits. The plan's confirm, reject and PUT mutations are the first. The client (`api/client.ts`) retries once on a 401 after renew, for every method, POST included.
- **Pair coverage.** `OneHomeTest` checks the schema's `reasonText` enum list against Java's `customerText()` list in order. No test checks all four if/then pairs against Java: `RecordRoundTripTest` checks DATE_UNAVAILABLE, and a fixture checks ADDRESS_NOT_SERVICEABLE. Option A reads the if/then pairs.
- **The Status page's source.** `RequestStatusPage.tsx:47` renders `sr.rejection.reasonText` from the API. It holds no text map.
- **Nav test.** `guard.test.tsx` "a customer is never shown ops nav items" checks "payment files" and "dead-letter" only. `OpsLayout` also has "Service requests" → `/ops/work-queue`.
- **Settings cache.** The settings PUT returns the stored settings (200 body). Whether the screen uses that body or refetches is not stated.
- **`decidedBy`** is `AUTO | CLERK | null`, "Never the clerk's name" (yaml l.1155). On the pending list it is always null.
- **Concurrent writers to the same files.** NIS-38 (portal auth hardening, UI, open) has a finding at `gen-api.mjs:64` (duplicate example names). NIS-13 (ops payment-file runs, UI, open) has the other placeholder in `routes.tsx:48` and shares the guard regex. Card history (90 days, `git log`): `routes.tsx` NIS-8, 9, 10, 11; `gen-api.mjs` NIS-4, 10; `display.ts` NIS-9, 11; `panels.tsx` NIS-9, 11, 44. The forest tool is not adopted, so no measured signals exist.
- **NIS-23** (Playwright move flow, Platform) does not depend on NIS-12. Its deps are NIS-10, 11, 14, 17, 21.
