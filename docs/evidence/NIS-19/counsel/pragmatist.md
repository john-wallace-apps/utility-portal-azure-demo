# NIS-19 (Payment Processor) counsel: Pragmatist

Mode: plan. Inputs: card at fde10c6 (plan plus amendment 1) and the Investigator's report. Clock read at Sat 2026-12-05 15:28 ET.

## Read

The scope is right. It meets the five ACs and nothing beyond them, it defers blob, watcher and archive to NIS-20 and NIS-29, and every deferral has its "if we do nothing" line. My concern is size and calendar, not scope. The estimate of about 550 code lines is low. Counting the units the plan and amendment 1 now name: parser and stage 1 (~130), CIS client with retry, token interceptor and 422 handling (~130), RunService with resume, advisory lock, chunk transactions and file-name guard (~170), outbox relay (~60), job entry point, exit codes and config (~70), PaymentReason enum, file source and Flyway seed wiring (~60). That is **about 600 to 650 code lines with no 422 pointer loop, or 700 to 750 with it**. Tests will pass 700: a stub CIS, a stub token endpoint, Testcontainers Postgres and Kafka, and seven deletion proofs. Expect 900 to 1,000. It stays in L. The re-plan trigger at about 1,100 matches the 2x gate.

Calendar: the card is labelled `sat` and is being planned at 15:30 Saturday. NIS-20 (local ingress, `sun`) needs it for Sunday's "drop to posted" milestone. It fits only if the build is done by about midday Sunday. So every cut below buys schedule, not polish.

## Smallest version that is right (about 600 code lines, about 850 test lines)

The plan as written, with three cuts. None of them touches a class-3 guard. The same-run DUPLICATE rule, in-file dedupe, ON CONFLICT, the started_at "today", "quarantined rows are final on resume", the counts tally and the advisory lock all stay.

## Recommendations, ranked

1. **Replace the 422 pointer-parse-and-resend loop with "quarantine the whole chunk as BAD_ROW, detail null".** Saves about 40 code lines, two tests and one deletion proof. It also removes the conflicts the Investigator found (#6): the contract says a 422 posts nothing and defines no per-row recovery, payment-file.md says detail is null for this code, and QuarantinedRow.detail allows ids and dates only. Stage 1 already catches every cause of a 422 the mock has (amount, paidOn, file name, account pattern, same id twice), so a 422 means stage 1 has a bug. It still satisfies the NIS-4 round-2 rule: every row of the chunk gets an outcome. *If we do nothing:* on a stage-1 bug, up to 499 good neighbours are quarantined. They were never posted, so ops can resubmit them. Nothing posts twice.
2. **Drop the per-chunk "progress counter". Write rows_posted and amount_posted once, at finish.** Investigator #11: the only counters are rows_posted and amount_posted. Incrementing them per chunk forces resume to reset or recompute them, which is a double-count trap on the flagged path, and it needs its own test. *If we do nothing:* the ops screen shows a RUNNING run at 0 rows for the few seconds a 1,845-row file takes.
3. **Replace the 255-printable-character file-name guard with the contract's own pattern, `^PAY-[0-9]{8}\.csv$`, checked before a run is created.** payment-file.md line 8 names the files this way, and payment.posted.v1 requires that pattern in `data.fileName` (Investigator, "left out"). One check replaces the 255 rule and also prevents events that break the schema. It costs the same as the current guard. Also generate one random W3C `traceparent` per run (about 5 lines). That is not tracing. The envelope requires the field, and NIS-20's consumers would otherwise reject the events.

## Small corrections (no size change)

- **Duplicate run means any finished status, not "FINISHED".** Finished is POSTED, NEEDS_REVIEW or REJECTED (Investigator #9). The seeded REJECTED PAY-20261201 must count as a re-drop.
- **"Real run on the Data lane stack" is not possible** (Investigator #19): the `data` profile has no mock-cis or keycloak. Do the real run on `--profile all`. Keep it: a stub CIS cannot catch drift from the real mock, and the lowercase run-id bug (NIS-16) was exactly that kind. Read-only use of Platform's compose. Do not edit it beyond the agreed append-only env lines.
- **Topic creation is Platform's** (NIS-25). Create the topic inside the Testcontainers test. Build no topic code in the processor.
- **Azure secret source** (Key Vault or managed identity, Investigator #18) is NIS-26's decision. The plan should say "from env; the Azure source is NIS-26" and build nothing for it.
- **Token interceptor until NIS-15 lands:** put it behind one small `TokenSource` method, so the swap to `ServiceTokens` changes one class. Do not gold-plate it (no caching beyond expiry).
- **Exit code 3 in Azure** (Operator's seat): a non-zero exit is likely retried by the job (Investigator, unverified). The cheapest fix is exit 0 plus a WARN log for a duplicate run. I flag it only; the Operator decides.

## Slope

Flat. It adds one module, and its only copied knowledge (the PaymentReason enum) is tied to the contract by a test and already routed to NIS-37. One gap on the board matters for Monday: **no card owns the blob file source and the archive step in Azure job mode.** NIS-20 builds the Azurite watcher, and NIS-29 only starts the job. *If we do nothing:* on Monday the Azure job receives a blob path it cannot read. Route it now as a line in NIS-20's plan: the blob `FileSource` plus archive-on-finish, written once, credentials by config, used by both the watcher and the job. Do not build it in this card.

## What would change my mind

- On cut 1: Risk or the Architect shows a real 422 that stage 1 cannot catch, so the cost becomes routine rather than a stage-1 bug. Then keep per-row recovery, but with detail null.
- On cut 2: the User advocate needs to show live progress during the demo. Then update the counters per chunk, but recompute them from scratch on resume.
- On the calendar: if by Sunday 10:00 the code is past about 800 lines, cut the concurrent-lock test down to a single deletion proof and move the remaining tests to review.
