# NIS-19 (Payment Processor) counsel: Compliance and security

Mode: plan. I read the plan and Plan amendment 1 at fde10c6, and the Investigator's report. I checked these on origin/main at fde10c6: `.env.example`, `docker-compose.yml`, architecture §5, the processor's `application.yml`, the mock CIS `ProblemAdvice`, the `payment.posted.v1` fixture, and the cis-internal paths.

## My read

On secrets and authorization the plan is mostly right. Amendment 1 fixes the Investigator's claim 17 (wrong env names): `CIS_CLIENT_SECRET` is mapped from `PAYMENT_PROCESSOR_CLIENT_SECRET`, which already exists in `.env.example`. Getting tokens through the shared `ServiceTokens` means there is one holder of the token logic, so the Azure switch happens in one place.

Things that are already safe:
- **Exposure.** Actuator exposes `health` only. The port is bound to 127.0.0.1. A Container Apps job has no ingress.
- **Events.** The event has no name, address or email fields: it carries ids, amount, date, method and file name.
- **422 problems.** The mock's 422 problems carry a pointer and the validation message, never the rejected value (ProblemAdvice, class 4 comment).

Nothing in the plan routes around authorization. The processor only calls `/internal/payments:batch` with its own service token. The account ids come from the bank file, which is the trusted input for this flow.

Three gaps remain, ranked:

1. **No test proves the secret and the token stay out of logs (class 1).** The plan says "never logged", but nothing checks it. The risky paths are failure paths:
   - a token-endpoint 401;
   - the CIS returning 5xx until retries run out, so the job exits 1 and Spring prints the exception;
   - a 422.

   Spring's `RestClientResponseException` message includes the response body, and an interceptor written while NIS-15 is pending is new code that handles the header.
   - **Fix:** one test with `OutputCaptureExtension` across a full run and those three failures. It asserts that neither the client secret nor the issued access token string appears in the output.
   - **Prove it by deletion:** add a debug log of the header and watch the test fail.
   - Size: about 40 test lines. This is a flagged path, so the test is required, not deferrable.

2. **"No row bodies at INFO" is weaker than the written rule.** database.md says `raw` and payloads are never logged, at any level. A malformed row is free text from outside: whatever the bank put on that line lands in a DEBUG log.
   - **Fix:** change the wording to "never, at any level".
   - On the same grounds, do not store the CIS 422 `<message>` in `quarantined_row.detail`. That field is "ids and dates only" (account-api:1200), and the ops console shows it. Copying another service's free text into a stored, displayed field is how class 4 leaks later, even though the mock's messages are clean today. Use a fixed text, or null as payment-file.md says. The Risk and Architect seats own the per-row-recovery question; this point is only about the text.
   - Size: zero code lines.

3. **The file name is the only outside string that reaches logs, the database and events.** Amendment 1 checks it for at most 255 printable characters. Use the event schema's `^PAY-[0-9]{8}\.csv$` as that check instead, and still refuse before a run row is created and before the name is logged. This closes log injection and odd names in `payment_run`, and it makes the producer valid against its own schema.
   - Size: about 2 lines, plus a test.

## Plan text to correct (no code)

- **Azure credentials.** Replace "Key Vault in Azure" with "in Azure, per NIS-26 (Azure token source); architecture §5 says managed identity". If NIS-26 picks managed identity, there is no processor secret in Azure at all.
- **Event Hubs auth.** The plan says Event Hubs SASL is set by config. Be explicit about what that means:
  - SASL PLAIN puts a namespace connection string in an env var. CLAUDE.md says "no connection strings in app settings".
  - If NIS-25/NIS-26 choose SAS anyway, it must be a Key Vault-referenced secret (the mock CIS DB-password pattern). The policy must be **Send-only on the `payments` hub**, never RootManageSharedAccessKey.
  - The other option is passwordless OAUTHBEARER with the job's managed identity.
  - This is Platform's decision. Route it to NIS-26, not this card.
- **Database login.** Follow the mock CIS pattern: `PAYMENT_DB_PASSWORD` from env, and in Azure a Key Vault secret reference, never a literal value.

## Gaps outside this card (record only)

- **The `cis.internal` role is shared by three clients and covers every `/internal/**` path**, including `/accounts/{id}/contact`. If we do nothing: a leaked processor secret can read every customer's contact details. That is demo data locally, but a least-privilege story to tell in the interview. It is a ratified design (NIS-4, NIS-21), and changing it is a contract card.
- **Write access to the drop container is the authority to post payments to any account.** It belongs to NIS-20 and NIS-29 (SFTP local user, the Logic App identity). If we do nothing: anyone who can write a blob can post money.

## Slope

The plan adds one secret consumer to an existing holder (`ServiceTokens`) and no new secret, so the slope is flat. None of my changes add a mechanism. Change 1 is a test, and changes 2 and 3 tighten wording and a check the plan already has.

## Recommendation

Proceed with changes 1 to 3, about 45 lines in total, and correct the plan text above.

**What would change my mind:**
- If NIS-15's `ServiceTokens` already ships a log-capture test covering these failure paths, change 1 shrinks to a single-run assertion.
- If John prefers to fix the event schema's file-name pattern instead of the processor's check, change 3 goes to NIS-43.
