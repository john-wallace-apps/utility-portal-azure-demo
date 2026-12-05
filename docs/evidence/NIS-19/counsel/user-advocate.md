# NIS-19 (Payment Processor) counsel: User advocate

Mode: plan. Plan and amendment 1 read at fde10c6; the Investigator's corrections are taken as fact.

## My read

**Is this the next thing? Yes.** The PRD's Sunday milestone (prd.md:103) is "a payment file from drop to posted", and NIS-20 (local ingress) and NIS-29 (Azure Logic App) wait on this card. It is the second half of the demo story. Its payoff on screen is concrete: row 117 takes Jordan's (`0000-1234-56`) balance from 128.47 to 0.00. John said "1. yes" to that on NIS-7. Then the ops screen shows PAY-20261204 as NEEDS_REVIEW, with rows 212, 877 and 1503 and their reasons. The plan delivers both. I have four concerns about what the clerk and the audience will see, ranked.

1. **The 422 detail text breaks the contract the clerk's screen is built on.** The plan writes "Refused by billing: <field> <message>" into `detail`. payment-file.md says `detail` is null for every code except the two duplicate cases, and that it holds "ids and dates only" (Investigator #6). The UI (NIS-13) and the account-api examples follow that contract. In the demo, stage 1 already catches everything the mock answers with a 422, so no clerk and no interviewer will ever see this path. **Smallest right version:** quarantine the chunk's rows as BAD_ROW with a null detail, as the contract says, and log the pointer at WARN with row numbers only. Drop the per-row pointer parsing and the resend-the-rest loop. That keeps NIS-4 round 2's rule (every row gets an outcome) and is roughly 60 to 100 fewer code and test lines. If John wants the richer text, it goes through NIS-43 (gated).

2. **A re-drop must not look like a failure, or look like nothing.** "What if the bank sends the file twice?" is the interview question this design answers best. Under the plan, a re-drop is a log line plus exit 3. In Azure, a non-zero exit is likely shown as a **Failed** job execution, and it may be retried (Investigator: unchecked, NIS-25 holds the job). That is red on screen at the very moment idempotency should look good. Then there is the rehearsal trap: if John rehearses with PAY-20261204 and nobody resets the database (NIS-30's runbook), the live drop does nothing on stage. **Ask:** give the duplicate-run outcome a non-failure exit (0, or whatever the Operator seat says the job treats as success). Keep a non-zero exit for "locked". Make the one INFO line unmistakable: "Duplicate run: PAY-20261204.csv already finished as run <id> (NEEDS_REVIEW); nothing posted." Showing it on the ops screen stays in NOT DOING, as the plan has it.

3. **The ops screen must read correctly while a run is RUNNING.** If the clerk refreshes mid-run, NIS-17 and NIS-13 show `startedAt`, `rowsPosted` and `amountPosted`. Two traps:
   - `started_at` is nullable, but the API requires `startedAt` (Investigator #11). Amendment 1 already makes started_at the resume "today", so set it when the run row is inserted, and set `received_at` with it.
   - Counters raised per chunk and then raised again by a resume's full re-read would show rows posted climbing past rows total. Reset `rows_posted` and `amount_posted` to 0 at the start of a resume, or write them only at finish. Either is a line or two.

4. **Payment events that consumers reject break the customer's half of the story.** `payment.posted.v1` goes to the Account Service and the Notification Worker (events.md:50). The envelope schema requires `traceparent`, and `data.fileName` must match `^PAY-[0-9]{8}\.csv$` (Investigator, "What the plan leaves out"). Without these, the customer's payment notice for row 117 may never arrive. **Smallest version:** one W3C traceparent per run, made up locally; no tracing work. Replace amendment 1's 255-printable-character file-name guard with the contract's `PAY-YYYYMMDD.csv` pattern, checked before any run row is written. The pattern implies the 255 limit, so one guard does the work of two (this deletes a check rather than adding one).

Also: in AC #1's test, assert that row 117 is POSTED to `0000-1234-56` for 128.47. That is the row the audience sees, and the assertion is one line. The plan's "real run on the Data lane stack" has to be the `all` profile (Investigator #19): that run is the evidence, so name it correctly.

## Smallest version that is right

The plan as written, with (1) to (4) above. Net size about the same or a little smaller: change 1 takes out more than changes 2 to 4 add. It stays in band L.

## Slope

Healthy. One card owns the processor's whole path, and the seams to NIS-20 and NIS-29 (`PAYMENT_FILE`, exit codes) are written down. The only drift is change 1, a feature nobody will see that also adds a second meaning to `detail`.

## Recommendation

Go, with changes 1 to 3 ranked as above. Change 4 overlaps the Architect's seat: I raise it only for its effect on the customer's notice, and I defer to that seat on how.

## What would change my mind

- If the Operator shows that a Container Apps job execution with exit 3 shows as success and is not retried, change 2 shrinks to the log wording.
- If John wants to show a billing refusal in the demo (a file built to trip the 422), the clerk needs readable detail text, and change 1 becomes a NIS-43 contract card rather than a cut.
