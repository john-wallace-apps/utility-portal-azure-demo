# NIS-10 counsel: Compliance and security (2026-12-05)

Material: the NIS-10 (service request wizard) plan at `d31fb93`, code at `61531ae`, the Investigator's
report, `contracts/account-api.openapi.yaml`, `apps/portal/src/{api/client.ts,auth/useSession.ts,main.tsx,routing/routes.tsx}`.

## My read

The plan is sound on security. None of the four never-exempt classes can be reached through the
plan as written, with one wording gap (F1) that could become class 4 if it is built one particular way.

- **Authorization (class 2).** The body carries no account id: `NewServiceRequest` has none
  (yaml:1036-1060), `client.ts` adds only the bearer token, and `notifyEmail` is a boolean, so no email
  travels either. `/requests/new` sits in the `customer-account` section of `routes.tsx`, so the guard
  test that walks the table covers the new screen without changes. The one id the client chooses is
  `stop.serviceAddressId`. The contract makes the server reject another account's id with a 422
  (yaml:1005), so the portal is not the guard. The plan says this ("the server is the guard").
- **Idempotency.** Keys are scoped per account on the server (yaml:259-260), so a guessable or reused
  key cannot return another account's request. `crypto.randomUUID()` is fine. Static Web Apps serves
  over HTTPS and the dev server runs on localhost, so both are secure contexts.
- **Customer data in logs (class 4).** The portal logs nothing (`client.ts` header). `package.json`
  has no telemetry SDK and no query devtools. TanStack Query v5 does not log failed queries to the
  console. The address in the `['address-check', address]` cache key lives only in memory.
  `clearingCacheOnSignOut` calls `queryClient.clear()`, which empties both the query and mutation
  caches, and `useSession` resets queries when the user changes. The wizard state is in `useState`, so
  the full-page redirect at sign-out drops it. A second 401 sends only the path (`/requests/new`) to
  sign-in, never the form.
- **Secrets (class 1).** The card touches none.
- **Exposure.** Nothing new is exposed. The card only calls three ratified customer operations.

## Findings (ranked; at most three)

**F1 (fix in the plan; class 4 mechanism if it is built the wrong way).** The plan says "The form has
no `<form onSubmit>`, so Enter in a field doesn't submit from review." It does not say whether a
`<form>` element exists at all. Suppose the step components wrap their inputs in a `<form>` with no
submit handler, and the inputs have `name` attributes (MUI `TextField` passes `name` through). Then
Enter in any field does the browser's default submit: a GET to the current URL with every field in
the query string. The street address, ZIP, phone and notes then land in the address bar, the browser
history, the `Referer` of the next request, and the Static Web Apps / gateway access logs. Fix (about
3 lines plus one test): use no `<form>` element, or `<form noValidate onSubmit={e => e.preventDefault()}>`.
Add a test: press Enter in an address field, then assert that `window.location.search` is empty and
that no POST was sent. Prove it by deletion like the other guards.

**F2 (a rule for the implementer; no extra code).** Render every server string as text: the 409/422
`detail`, `errors[].message`, and the user's own `notes` on review. No `dangerouslySetInnerHTML`, no
HTML in MUI `helperText`. Tokens live in `sessionStorage` (`oidcClient.ts:18`), so an XSS here would
mean token theft. React escapes text by default, so this costs nothing. It belongs in "For the
implementer" so a reviewer can check it. Also: tests and the PR must never `console.log` a captured
request body. Sample data makes this harmless today, but the habit is the guard.

**F3 (for NIS-14, Account Service create-request, not this card; note it on NIS-14).** The body
NIS-10 sends puts an address, phone and notes into `payload jsonb`. On the server side: (a) if
`serviceAddressId` is unknown, or belongs to another account, the 422 must say the same thing in both
cases, or the 422 becomes a way to discover which ids exist (the contract uses 404-not-403 elsewhere
for this reason, yaml:24); (b) the outbox event and logs carry the request id and account id, never
the payload. Both are class 4 and 2 on NIS-14's flagged paths, so they are not this card's code.

## Smallest right version

The plan as written, plus F1's guard and test and F2's line in "For the implementer". About +15
lines. It does not change the band.

## Slope

Neutral. The card adds no new home for auth, scoping or logging. It uses the one client, the one
route table and the one cache-clearing path that are already there.

## Recommendation

Proceed. Make F1 a named guard (e) in the risk-flag list. Add F2 to "For the implementer". Put F3
on NIS-14 as a note.

## What would change my mind

- A telemetry SDK (Application Insights JS) added to the portal before this lands. It records page
  URLs and failed-request data by default, which turns F1 from possible into likely, and it would need
  its own review for body and URL capture.
- Wizard drafts persisted to `localStorage` or `sessionStorage` (now NOT DOING). That would put
  addresses on disk past sign-out, and sign-out would then have to clear them.
