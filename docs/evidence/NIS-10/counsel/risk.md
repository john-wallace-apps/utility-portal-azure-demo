# NIS-10 counsel: Risk steward (plan mode, 2026-12-05)

Material: the NIS-10 (service request wizard) plan at `d31fb93`, code at `61531ae`, the Investigator's
report (its corrections are taken as fact: #24, a duplicate service request is not class 3 literally;
no portal path is in the `card-review.md` §1 table).

## My read

Nothing this card does is irreversible. A duplicate service request is a pending row an ops clerk can
reject (NIS-12); no money moves and no event is published by the portal. So I do not treat it as
never-exempt. The flag is still right: duplicate prevention is the card's one real guard (AC #3).
**No never-exempt finding for John.** Walked step by step:

- **Class 1 (secret):** the card handles no secret. The token is added by `client.ts`. `crypto.randomUUID()`
  makes an idempotency key, which is not a secret. Do not add a `Math.random` fallback for non-HTTPS:
  let it fail loudly (Azure is HTTPS, local dev is localhost).
- **Class 2 (authorization):** no account id is sent (`client.ts` never adds one). `serviceAddressId` comes from
  the account's own list, but a hand-crafted id belongs to the server to refuse. That guard and
  "one account's key never returns another account's response" (yaml:262) are **NIS-14's** flagged
  tests, not this card's. A hand-off note, not a finding here.
- **Class 4 (customer data):** the portal logs nothing, there is no telemetry SDK (`package.json`), and
  sign-out clears the query cache that holds the address key (`useSession.ts:65-71`). The one way left
  for an address to leak is a URL. Gateway access logs and browser history record paths and query
  strings. Implementer rule: **wizard state never goes in the URL or query string** (no `?line1=`, and
  no step state carrying fields).

## How it can malfunction (duplicates)

1. **Double click.** The in-flight ref and `disabled` stop it, and if they fail the shared key is the backstop. Covered.
   The ref must also be released on error, or RETRY is dead. Test that.
2. **Timeout or 5xx, then RETRY.** The same body gives the same key, so the server returns the original. Covered.
3. **Timeout or 5xx (outcome unknown), then BACK, edit, SUBMIT.** `keyFor` sees a new body and makes a new key.
   If A was committed, **A and B both exist**, and the user cannot find A (there is no list endpoint, account-api.md:62).
   Worse: A, then edited to B (also a 5xx), then reverted to A gives a third key, because `keyFor` only remembers the
   LAST body. The plan's "one key per reviewed body" is right only after an answer that **proves
   nothing was created** (400, 401, 403, 422, 429). After an unknown outcome (network error, 5xx) the
   key must stay **pinned** whatever the edits. Then the server settles it: A was not created means B is
   created under the key, and A was created means 409, which the plan already handles. No contract change:
   server semantics are unchanged, and only the NIS-4 card's portal restatement is refined. About 5 lines and one test.
4. **Where the key state lives.** The plan calls `idempotency.ts` "pure", but `keyFor` holds state. If that
   is module-level, it outlives the wizard and the signed-in user. Two cases: an identical second MOVE later in the tab is
   silently swallowed, and the key is reused across a sign-out and sign-in to another account (safe only if NIS-14
   scopes the key per account). Keep the state in `NewRequestPage` (`useRef`), dropped on 202 and 409,
   and keep `idempotency.ts` a pure function of `(state, body, lastOutcome)`. Zero extra lines, just placement.
5. **Reload or second tab after a lost 202.** A fresh wizard means a new key, which can mean a duplicate. Accepted under NOT DOING,
   but the plan's line ("the demo never reloads") should say the real cost. *If we do nothing:* a reload
   after a lost response can create a second request, which ops rejects.
6. Retries that are safe as they stand: `client.ts` re-sends the same headers after a 401 renew (same key). `useMutation`
   does not retry by default. The default `useQuery` retries x3 on `/addresses/check` are a read, so harmless.

## Ceremony check

Deletion-proofs (a), (b) and (c) are worth it. (d), the 409 reset, is UX, not a guard: an ordinary test is enough,
so drop its deletion-proof. AC #3 needs a test handler that **counts calls and records the header**
(Investigator #16: `respondWith` does neither). Add a deletion-proof for the pin (item 3): remove it, and an
edit after a 503 sends a new key.

## Recommendations (ranked)

1. **Pin the key after an unknown outcome**, and rotate it only after a response that proves nothing was
   created. About 5 lines and 1 test, proven by deletion. It replaces the plan's rule "editing after a failed
   submit makes a new key", which holds only for 4xx.
2. **Key state per wizard instance**, reset on 202 and 409. Placement only.
3. **Implementer rule: no form data in URLs.** Plus a hand-off note to NIS-14: test the per-account key scoping
   and `serviceAddressId` ownership as flagged guards.

Size: under 20 lines on the ~700 estimate. Slope: flat. Nothing new to own; it tightens the one guard
the card exists for.

**What would change my mind:** if NIS-14 compares bodies loosely (for example it ignores `notes`), the pin could
turn an honest edit into a confusing 409. Then I would accept the duplicate risk and record it as a gap. Also, if the
Pragmatist shows that the demo path can never hit a 5xx (local and Azure both), item 1 could drop to a recorded
gap at low, because it is not never-exempt.
