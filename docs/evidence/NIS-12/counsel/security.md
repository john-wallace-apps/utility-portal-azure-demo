# NIS-12 counsel: Compliance and security (plan mode)

Material: the plan at 6ed533a, the Investigator's report, the worktree at main ea0ca91. 2026-12-05.

## Read

The plan is sound for my seat. The screen adds no new exposure, no secret and no auth code. The real
role gate is on the server: NIS-17 AC #1 says "a non-ops-admin token gets 403 on every ops endpoint,
guard proven by deletion", and NIS-16 gates Mock CIS `/api/**` on aud account-api AND role ops-admin.
The portal guard is for presentation only, as `RequireAccess.tsx` says. Roles come from `/me`, not
from parsing the token in the browser. `useSession.ts` already runs `resetQueries` when the user
changes and `clear()` on sign-out, so ops data (service addresses) in the cache does not carry over
to a customer who signs in next in the same tab. Option A is also the safest choice for customer
data: with no free-text field, a clerk has nowhere to type personal data that could reach a customer.
And because NIS-17 builds the event from the code alone (`ServiceRequestRejected.of(code)`, AC #9), a
tampered client cannot push its own text to the Status page either.

What the work items carry: addresses, account ids and `notifyEmail` (a boolean). They hold no names
and no email addresses. `decidedBy` is never the clerk's name. So class 4 comes down to keeping
addresses out of the console, logs and error text.

## Smallest right version: the plan, plus three small items (about 15 test lines in total)

1. **Write the guard test's new "no ops screen" check so that it is no weaker than the old one.** The
   check now keys on `/arrives with NIS-1[23]/`, a phrase that this card removes from one of the two
   routes. Key it on the ops app bar ("Operations"), which every ops route shows, plus the plan's
   "no `/ops/` request". Make the request assertion cover all four non-ops states (customer, no roles,
   loading, error), not just customer and noRoles. That network assertion is the real class-2/class-4
   proof: it shows that no addresses are fetched for anyone without the role. Prove it by deletion,
   as the plan says.
2. **Add "Service requests" to the "customer is never shown ops nav items" test.** Today that test
   checks only payment files and dead-letter (Investigator, "Nav test"). It is one line.
3. **Never render `error.message` or `problem.detail` from a mutation.** `ApiError.message` is set to
   the server's `detail`. The 409 notice and the generic failure must both use fixed copy. A reviewer
   can check this: grep the new files for `.message` and `.detail`. Also no `console.*` in
   `src/ops/**` or `src/pages/ops/**`.

**Off this card, a note for the Platform lane:** NIS-30 (prove it on Azure) lists no negative probe.
Add "a customer token gets 403 on `/api/ops/work-queue` through APIM, and an ops-admin token gets
200" to its evidence. That is where class 2 is proved for real. The project's own rule applies: an
unauthenticated probe cannot see an authorization failure. NIS-12 cannot prove it, because it runs
on mocks.

Two things look fine and need no action. The 401 renew-and-retry on confirm and reject is safe: a 401
means the server never acted, and a duplicate decision returns 409 anyway (this is not a payment).
The screenshot uses the contract's sample data (a fake brand and fake addresses). Do not capture
DevTools or the network panel, which would show a bearer token.

## Slope

CLEAN for security. The change adds no auth mechanism and no secret path, and no data leaves the
browser. It removes a weak test key (the placeholder text) in favour of a stronger one (no request
is sent).

## Recommendation

Go with option A, with items 1 to 3 folded into the existing test list. Send the NIS-30 note as a
card note from this card. No never-exempt finding needs John at plan time.

## What would change my mind

- `/ops/settings` or the work-queue route turns out to sit outside NIS-16's ops-admin gate. That is
  a finding for NIS-17 or the gateway config, so check it before NIS-30.
- The plan adds any free-text field, or any text from the clerk reaches the event.
- The guard check ends up keyed on the page heading alone, with no network assertion.
