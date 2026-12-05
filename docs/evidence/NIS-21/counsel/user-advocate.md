# NIS-21 counsel: User advocate (2026-12-05)

Input: NIS-21's plan at 6e63a2e, the Investigator's report (its corrections taken as fact), the PRD,
contracts/account-api.openapi.yaml, apps/portal/src/auth. Read-only.

## Read

**It is the next thing.** No one can sign in to anything until this lands. Without it, the move flow,
the ops console and NIS-23 (the move-flow Playwright video) have no tokens. It is also the demo's
fallback identity provider: if Azure is not serving by Monday 6 PM, the tunnel fallback (ADR-006)
puts this local Keycloak in front of the interviewers on Wednesday. So its login screen is a demo
screen, not just test plumbing. Scope is about right. The parts no one will see (the traversal 400,
the stub-upstream gateway test) cover never-exempt class 2, so they stay.

**Where a person would trip:**

1. **The ops clerk has no name or email, so the ops half of the demo dead-ends.** This is the one
   that matters. In the plan, ops has only a role. Per the Investigator, Keycloak 24+ requires email,
   first name and last name by default and has VERIFY_PROFILE on. So at login the presenter would get
   an "Update your profile" form in the middle of the walkthrough. If that is skipped,
   `/me` (`Me` requires `name`, `givenName`, `email`; spec:856) has nothing to return, and
   useSession.ts sends a failed `/me` to the error page. The contract already names this person:
   **Avery Patel, a.patel@example.com** (spec:72-74, matching the portal fixture renderApp.tsx:23).
   Give ops that profile. For both users, set `emailVerified: true`, no required actions and a
   non-temporary password. test-realm.sh should check name, given_name and email on both tokens. The
   curl PKCE login would catch a profile form, but only by failing with a confusing message.
2. **What the login page says.** The default Keycloak page shows the realm's display name, so with
   no display name the audience reads "demo-utility". Set `displayName` to "Demo Utility Co.". Keep
   self-registration, "forgot password" and "remember me" off, so the page has no links that go
   nowhere. That is about 3 lines. A custom theme is not worth it.
3. **Session length for the presenter.** A 30-minute access token covers a 10-15 minute walkthrough.
   But refresh is still bound by Keycloak's 30-minute SSO idle default (Investigator: from memory,
   unchecked). If John signs in during setup and then talks for 30 minutes before driving, the next
   call fails and he is sent to sign in again in front of the panel. Set SSO session idle to about 2 h
   and max to about 10 h on this local realm only. That is 2 lines, with no security cost on loopback.
4. **Step 7's drive is described wrongly** (Investigator #11 and the `/me` note). On main today,
   `/api/me` returns Spring's 404, not 502, and the portal then shows its error page after a good
   login. That is fine for this card. But the card should say what the drive actually proves (the
   Keycloak login page, the redirect back to `/auth/callback`, and the gateway route and CORS with
   the real token, checked by curl), and record "portal reaches a screen" as waiting on `/me`
   (NIS-16). Otherwise the screenshot reads as a broken portal.
5. **Tunnel fallback origin.** One `${PORTAL_ORIGIN}` per stack is the right choice. NIS-24 will need
   the tunnel hostname as a redirect URI. A one-line note to NIS-24 now ("set PORTAL_ORIGIN to the
   tunnel origin, or add a second origin variable") saves a surprise on Monday night, which is when
   the fallback would be decided.

Sample data holds: example.com emails, the 0000-1234-56 account, and no real utility's name or look.

## Smallest right version

The plan as written, plus: the Avery Patel profile on ops; `emailVerified` and no required actions
on both users; the realm display name "Demo Utility Co."; a longer SSO idle on the local realm; name
and email assertions in test-realm.sh; and the step 7 wording. About 20-30 more lines in total, well
inside the L band.

## Slope

Flat. Every addition is a realm field or an assertion. No new mechanism, and nothing to maintain.

## Recommendation (ranked)

1. Give ops the contract's identity (Avery Patel, a.patel@example.com) and turn off required
   actions and profile verification for both users. Assert the claims in test-realm.sh.
2. Set the realm display name to "Demo Utility Co." and the local SSO idle to about 2 h.
3. Restate step 7 as the proof it is, and leave a tunnel-origin note on NIS-24.

## What would change my mind

- On item 1: a run of Keycloak 26.8 that shows a user with no email or name logs in without a profile
  form, and Account Service deciding to return placeholders for missing claims. The second would be a
  contract change, which is its own card, and I would still oppose it.
- On item 3 of the reads: John saying the demo always signs in fresh right before driving.
