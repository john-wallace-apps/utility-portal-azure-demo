# NIS-9 (Overview and Billing screens): Risk steward, plan mode

## Read

I agree the card is unflagged. Nothing in it can't be undone: the screens are display-only, store nothing, publish nothing and change no contract. I walked each never-exempt path against the code at 8673b94:

- **Another account's data shown (class 2/4).** The four GETs send no account id (client.ts lines 35-37; Investigator #13), so the server's token decides. The other way it could go wrong is the browser cache: jordan signs out, ops (or another customer) signs in on the same tab, and the cached `['account','summary']` data is shown for a moment. The new keys don't include the user's subject. But NIS-8 already guards this. `clearingCacheOnSignOut` calls `queryClient.clear()` before the redirect (useSession.ts line 69). `useSession` calls `resetQueries()` when the subject changes (line 37). Both are tested (useSession.test.tsx lines 89-109). The new queries use the same QueryClient (main.tsx line 22), so they're covered with no extra work. The live jordan-then-ops check is the real-world test of this path. **No finding.**
- **A non-ops-admin reaching an ops screen (class 2).** The plan only replaces the `/overview` and `/billing` elements in routes.tsx, inside the existing customer-account guard (RequireAccess fails closed). One thing to watch: the implementer must replace the element *inside* the existing `RequireAccess` wrapper, not re-declare the route outside it. The reviewer can check this in one diff line. That is a code-review point, not a plan change.
- **Payments (class 3).** Read-only. "Pay now" calls the snackbar and fakes no result. The plan says so ("none fakes a result").
- **Customer data in logs (class 4).** The plan bans console logging. The error panel should show a fixed sentence plus Try again, never the response body or the error's message. With no 500 declared on these operations, the body is whatever the gateway or service returns.

## Findings

1. **Live-check evidence can commit a token (class 1, and class 4 for the token's name/email claims). Not in the plan; not a NOT DOING item.** How it happens: during the live sign-in check with jordan and ops, the author saves a Playwright trace, a HAR, or a screenshot with devtools/Network or local storage open, into `docs/evidence/NIS-9/`. These capture the bearer token, the id_token (`id_token_hint` in the sign-out redirect), and the account_id, name, given_name and email claims. `.gitignore` covers `playwright-report/` and `test-results/`, but not `*.har`, `*.zip` traces, or anything under `docs/evidence/`. Once pushed, it is in git history. The tokens expire in 30 minutes and the users are fake, so the real harm is low. But the class says one occurrence counts, and a history rewrite on a shared repo in demo week is expensive. **Fix here, cost: one line in the plan.** The live check's evidence is a written note (user, landing page, signed out yes/no) plus screenshots of the app viewport only. No HAR, no trace, no devtools capture. DEMO_USER_PASSWORD is typed from `.env`, never written into the card, journal or PR. This needs no new mechanism.
2. **Error panel copy (class 4, minor).** Add "the error state shows fixed copy, never the response body or `error.message`" to For the implementer. Cost: one line. Without it, a service's error body (possibly echoing request data) reaches the screen and any screenshot of it.

## Ceremony to avoid

- No situational security seat.
- No flagged-path tests.
- No per-subject query keys: the cache reset already holds that rule in one place, so adding the subject to keys would copy it.
- No new test that cached account data clears on sign-out: NIS-8's test owns that guard.

The plan's unflagged test set is right.

## Smallest right version

The plan as written, plus the two lines above. Size change: about 0 code lines.

**Slope:** clean. The card adds one holder per concern and no new mechanism near a guarded path.

**Recommendation:** proceed once the two lines are added. Finding 1 is never-exempt by class, so it goes to John: fix it here, in the plan text (recommended, because it costs one line).

**What would change my mind:** if the screens added any parameter the server reads as an account selector (a query string, a path id), or any request body, the card becomes flagged (class 2) and needs a security seat. The same applies if the live check's evidence is to be a recorded Playwright video or trace: then the evidence path needs an ignore rule and a scrub step.
