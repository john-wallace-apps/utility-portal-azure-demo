# NIS-11 counsel: Risk steward (plan, 2026-12-05)

Material: NIS-11 plan at 3d89b66, the Investigator's report, and the worktree's `api/client.ts`, `auth/useSession.ts`, `main.tsx`, `mocks/browser.ts`.

## Read

No never-exempt finding. The card is read-only display over one account-scoped GET, and the plan's "unflagged" holds. I walked the four classes as failures:

1. **Secret.** Nothing new is configured or stored. The support reference is a W3C trace id (32 hex): an identifier, not a credential. Showing it in full is safe.
2. **Authorization.** Failure path: customer A opens `/requests/SR-of-B`. The portal sends only the encoded request id through `client.ts`, which adds A's access token and never an account id. The guard is the server's 404 (contract `account-api.openapi.yaml:339-366`), built in NIS-14, which is flagged there. Nothing on this page can widen that, *provided the page calls `api.request` and never `fetch` directly*. The plan's 404 notice ("We couldn't find that request") is the right copy: it does not distinguish "not yours" from "doesn't exist".
3. **Payment.** Not touched.
4. **Data leak.**
   - *Across users in one browser*: the query key `['service-request', id]` is not user-scoped, but `useSession` runs `resetQueries` when the token's subject changes (`useSession.ts`, the class-4 comment). A poll still in flight at sign-out cannot show B's data to A, because the redirect drops the page and the reset wipes data. Covered already; no per-user key needed.
   - *Into logs*: the plan says no logging, and `client.ts` logs nothing. Hold it there: no `console.*` in the error or 404 paths, and no error reporter that dumps the response.
   - *On screen*: the only personal item is "Updates to <email>", the session's own `me.email`. That is correct. `reasonText` is shown as received; React escapes text, so render it as text (no `dangerouslySetInnerHTML`, no markdown).
   - *Screenshot in the PR (AC4)*: this is the one thing here that is permanent (GitHub keeps PR images). Under MSW the page shows `j.rivera@example.com` and SR-10482: sample data. Take the screenshot on MSW, as the plan says, and not against a tenant user whose address is real.

**Cannot be undone:** only the screenshot. Everything else is display code. The plan's Reversibility line is right.

## Against ceremony

Do not add guard-by-deletion tests, a user-scoped query key, or a 403 branch. The account guard lives on the server, and portal-side checks would be a second holder that proves nothing. The plan's unflagged test list is enough. The Investigator's #19 (production retries 3 times, so the 404 notice takes about 7 s) costs demo polish, not safety; NIS-44 owns it.

## Outside this card (pointer, not a finding)

Investigator #17: `RejectDecision.reasonText` in the HTTP contract is still free text (1-500 chars), while the event schema pins the canned text per code. If a clerk could type free text, the "as received" display could show whatever the clerk typed, in theory including another customer's details, which is class 4. That gap is closed at NIS-12/NIS-14 (ops endpoint, server-side). It cannot be closed by mapping codes in the portal, which John has ruled out. The Architect's seat owns the contract mismatch. I note only that the class-4 tail sits there and not here.

## Smallest right version

The plan as written, about 260 lines. Slope: flat; no new mechanism.

## Recommendation (ranked, all one-liners in "For the implementer")

1. All calls go through `api.request` (no direct `fetch`); the request id is the only identifier sent.
2. `reasonText` and the problem detail are rendered as plain text and never logged.
3. AC4's screenshot is taken on MSW sample data only.

**What would change my mind:** the page reading a second endpoint that takes an account id, a new error reporter or telemetry hook in the portal, or the screenshot coming from a real tenant user. Any of these would make the card flagged.
