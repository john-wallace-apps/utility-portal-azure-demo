# NIS-21 counsel: Pragmatist (2026-12-05, plan mode)

Input: the NIS-21 plan at 6e63a2e, plus the Investigator's report (its corrections are taken as fact below).

## My read

The scope is right, and close to the smallest version that unblocks UI (the live sign-in on NIS-9, which needs the VITE_* keys), Services (an issuer and client ids) and NIS-23/24/26. It does not build what other lanes own. The service client wiring is deferred to NIS-15/18/19, the tunnel to NIS-24 and Entra to NIS-26. Choosing one `${PORTAL_ORIGIN}` per stack (b) over five static origins (a) is the smaller and tighter option. Including all four confidential clients now is cheap: about 25 JSON lines each, and it saves a Platform re-touch every time a service arrives. Keep them.

Calendar: it is Saturday 13:42 ET, and this is Saturday foundation work. An L card started now lands tonight if nothing surprises us, or Sunday morning if Keycloak does. Sunday's local end-to-end run needs it. So it fits the day, with no slack.

## Size, honestly

The plan says ~660 lines. My estimate is 700 to 900. Where it grows:
- **`test-realm.sh`** (planned at about half of the 300 test lines). A curl-driven PKCE login means scraping Keycloak's login form action URL and cookies, then doing the code exchange, for two users, plus client-credentials tokens for four clients and a JWT decode in bash. Realistic: 200 to 300 lines on its own, and the most likely place to burn hours (the form HTML, VERIFY_PROFILE, cookie jars).
- **The realm JSON.** A hand-trimmed export with a declarative user profile, five clients and mappers is 250 to 350 lines.
- **Fixes the plan does not yet hold** (from the Investigator): the gateway's `conf.d` must be writable for envsubst, `test-realm.sh` must not run a bare `docker compose` in a worktree, and the ops user needs a profile. Small in lines, but each costs a debug loop if found at build instead of now.

Re-plan trigger: 1,500 lines is above CLAUDE.md's gate (about 2x the planned band, which is ~1,300 on 660). Set it to **~1,300 code lines, OR not merged by Sunday 12:00 ET**. Calendar is the real scarce resource here, and there is no time trigger today.

## Smallest version that is right (rank 1 to 3 changes)

1. **Add the ops user's profile now, and fix the realm test's compose call.** Give ops Avery Patel, a.patel@example.com (the spec example and the portal fixture). Without them Keycloak 24+ sends ops to "update profile" at login: the curl login fails, and `Me` lacks required fields. About 5 lines. Run `test-realm.sh` through the lane-stack compose wrapper or an explicit project name, never a bare `docker compose` in a worktree. Not polish: without these, AC #2 cannot pass.
2. **Narrow step 7 (drive it) to what it can prove today.** The Investigator found `/api/me` returns Spring's 404, not 502. The portal then shows its error page after a good login, because a token alone never grants a screen. So the drive proves: Keycloak redirects back to `/auth/callback`, and the `/api/me` request carries a bearer and gets ACAO for the portal origin (network tab screenshot). Stop there. The full live sign-in to the Overview screen belongs to NIS-9's carried AC #1, once Account Service serves `/me`. If we do nothing: the implementer chases a "502" that never comes, or tries to make the portal render.
3. **Delete the planless lines.** "I'll run the forest tool at build": no forest tool exists here. Fix "ADR-006 names Keycloak and nginx" to architecture.md §4. Fix "the access log carries the request line only": it also logs user agent, referer and XFF, which still contain no PII, so the class-4 conclusion holds. Zero lines, but each is a review finding avoided now instead of in round 2.

## What I would NOT trim (never-exempt or a guard on a flagged path)

Keep all of these: the admin-only `account_id` plus the REST-API change attempt (class 2), the raw-URI traversal 400 and the `/internal` 404 (class 2), the audience-mapper scoping and "only mock-cis holds account.internal" (class 2), and the placeholder-only secret check (class 1). The deletion proofs for these are cheap and required. The Risk and Security seats own whether Keycloak's own event log (usernames or emails on login errors) needs action. I do not defer it.

## What I would trim if the day slips (in this order, each with its cost)

- **The deletion proof of the PKCE-required attribute**, keeping the negative test itself. If we do nothing: PKCE is still asserted. Only the "test fails without the guard" evidence is missing for one hardening that is not never-exempt.
- **The `stack` CI job as a separate job.** Run `test-gateway.sh` in the existing `tools` job (docker is available on ubuntu runners, and it takes seconds). Leave `test-realm.sh` there too, or local plus advisory. NIS-23 (the move-flow e2e) needs a compose-in-CI job anyway, so shape it once for NIS-23 to extend, not twice. If we do nothing: one more ~30-line job that NIS-23 later forks or duplicates.

## Slope

One card adds one new home per fact: the realm file for clients, the template for routes, and §5 for the names. It does not patch a homeless concern. The one debt is the second home for placeholder defaults (compose `:-local-only-…` plus .env.example). The NIS-6 precedent makes it accepted, not new. Verdict: fine.

## Recommendation

Approve with changes 1 to 3 and the new re-plan trigger (1,300 lines or Sunday 12:00 ET). Build the realm and `.env.example` keys first, and tell UI and Services the names as soon as the realm imports, so their work is unblocked before review finishes. Do not split into two PRs: the review overhead costs more than it saves at this size.

## What would change my mind

- If `${ENV}` substitution fails for client secrets or passwords on 26.8 (the Investigator could not check this), the kcadm init container adds about 100 lines and an hour. Then I would cut the CI realm test to local-only and keep the gateway test in CI, to hold Saturday.
- If NIS-23's planner already intends its own CI stack job, the separate `stack` job here becomes pure duplication, and I would push harder for the `tools` job.
