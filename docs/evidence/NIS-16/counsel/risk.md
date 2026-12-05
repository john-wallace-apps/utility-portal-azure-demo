# NIS-16 counsel: Risk steward (plan mode, 2026-12-05)

## My read

The plan holds its class-3 core: the primary key is the guard (a plain INSERT, catching only `payment_pkey`), the whole batch is checked before anything is written, every row commits on its own, and ON CONFLICT is rejected for the right reason (dropping the key must show a double post, not an error). It is a flagged path, and the plan already names its tests and its proofs by deletion. What can't be undone here is a ledger row posted twice and a guard that tests only seem to cover. Elsewhere, speed. I walked through the failure cases. Three of them get past the plan as written. None needs a new mechanism.

## Failure walks that get through today

1. **The guard under test is not the guard that ships (class 2).** The plan swaps "the app's decoder" for a test one "with the same validators". If the test builds its own decoder and adds the validators itself, deleting the audience or issuer check from the *production* builder fails no test, and the proof by deletion proves nothing. Second path: `JWT_ISSUER_URI` is unset in a new environment (the compose mock-cis service sets no JWT env today, Investigator). A Nimbus decoder built from the JWK URI alone checks only timestamps, so issuer validation is silently gone. **Fix:** one production factory takes the key source as its only parameter, and tests pass the test key into that same factory. The swap lives in `src/test` only, never a profile or a property. Startup fails if the issuer, JWKS or audience setting is blank. Add one test for the blank setting. About 15 lines.
2. **Customer address text in logs (class 4).** The plan's log-capture test covers request bodies. But a wrong-type or malformed JSON body on `/addresses/check` throws `HttpMessageNotReadableException`. Its message quotes a fragment of the input ("Cannot deserialize ... from String \"12 Elm St\""), and Spring's default resolver logs it at WARN. Boot's default problem `detail` can carry the same text. **Fix:** the 422 handler for unreadable bodies logs only the exception class and pointer. The log-capture test sends a malformed address body and a wrong-type one, and asserts that neither the log nor the `detail` contains the input. About 10 lines of test.
3. **AC #2 as worded is trivially true; the real risk is the resend.** A row is one INSERT, so no row can be half-posted. The class-3 risk is a failure at row k followed by a resend. **The test should be:** inject a DB failure at row k (5xx), then resend the same body. Assert one ledger row per paymentId, rows before k come back DUPLICATE with the caller's own runId, and row k onward comes back POSTED. Also assert that the duplicate's original is read **after** the row's transaction has rolled back (Investigator: Postgres aborts the transaction on the key violation). Read inside it, every duplicate turns into a 5xx, which is safe but means a resend never converges.

## Notes for the implementer (no new mechanism)

- Drop `payment_pkey` only in a Testcontainers database, never in the Services lane stack's Postgres. A key left dropped on a shared stack is a live double-post path for every lane's drive.
- Drive evidence: redact the throwaway Keycloak client secret and the bearer tokens from anything under `docs/evidence/`, the journal or the card (class 1). Generate the test RSA key at runtime and never commit a PEM.
- Leave `org.springframework.security` logging below DEBUG in committed config.

## NOT DOING, checked against the never-exempt class

None of the NOT DOING items qualifies. One adjacent item: the contract says `/contact` is "Notification Worker only", but all three clients share `cis.internal` (architecture §5), so the Account Service can read names and emails. A leak still needs a second bug in the Account Service's scoping, which is NIS-14's flagged path. That is not a mechanism this card can reach. Put it in NOT DOING with "if we do nothing: any cis-internal client can read contact data; scoping in the Account Service is the only guard".

## Against ceremony

- No concurrency test for duplicate posting. Two concurrent INSERTs of one key is Postgres's own guarantee, and the drop-the-key proof already shows the guard is load-bearing.
- No per-caller roles for `/contact` now: that would be a contract and realm change (NIS-21) for a demo with three trusted clients.
- The ACCOUNT_NOT_FOUND-before-DUPLICATE precedence posts nothing either way, so it is harmless. One line in a code comment is enough.

## Slope

Flat. The plan removes future copies of the JWT setup (NIS-14/15/17) and adds no new state or approvals. The changes above add about 25 lines of code and tests.

## Recommendation (ranked)

1. One production decoder factory with the key source injected, startup fails closed on blank settings, and the proof by deletion runs against that factory (class 2).
2. Unreadable-body handling that never quotes input, and the log-capture test extended to malformed and wrong-type address bodies (class 4).
3. Reword AC #2's test as "fail at row k, resend, ledger once per id", with the duplicate's original read after rollback (class 3).

## What would change my mind

On 1: a test that already calls the production decoder builder, with only the JWK source stubbed. On 2: a captured WARN log from Boot 3.5.16 showing no input text for a wrong-type field.
