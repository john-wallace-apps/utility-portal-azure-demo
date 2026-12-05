# NIS-16 counsel: Pragmatist

Mode: plan. Material: the NIS-16 Implementation Plan at 91c342a, with the Investigator's report treated as fact.

## Read

The plan is close to the smallest version that meets the card. Six of the eight acceptance criteria are class 2 or class 3 (auth bypass, payments posted twice or lost) and cannot be trimmed. The deferrals are well chosen: the run-id path goes to NIS-17, compose to Platform, the realm to NIS-21, ops endpoints to NIS-17. Each has its "if we do nothing" line.

**The calendar is the real risk.** It is 13:36 on Saturday. This card blocks NIS-15 (billing reads), NIS-17 (work queue) and NIS-19 (the Data lane's payment processor), so Sunday's local end-to-end run waits on it. My guess (unmeasured) is that it lands Sunday morning, not Saturday night. Build in this order so the blocked lanes can start against a branch build if they need to: security and the batch first, then summary, then the other reads and the address check.

**The size band is low but honest.** It will grow in three places:
- whole-batch and address validation, with JSON pointers;
- problem+json handlers;
- the summary selection SQL.

Realistic: about 750–900 code lines and 700 or more test lines. That is still L. The 1,200-line trigger is stricter than the project gate (about 2x the band), which is fine. Add a checkpoint: at about 900 code lines, write one line on the card saying where it grew.

**Slope: acceptable.** Building `service-security` now is justified, because NIS-14 AC #6 needs the same audience+role guard within days, and moving a guard on a flagged path later means proving it again. Not trimmed, because they are never-exempt: the captured-log test (class 4), all four proofs by deletion, and the real-token drive.

## Changes, ranked

1. **Delete the account pre-check. Let the INSERT decide.** Use a plain INSERT and map errors by constraint name: `payment_pkey` gives DUPLICATE; the account FK (default name `payment_account_id_fkey`, unverified) gives ACCOUNT_NOT_FOUND. Any other error is rethrown.
   - This saves one query per row and some code.
   - It settles the precedence the Investigator found open. My guess is that Postgres checks the PK index before the FK trigger, so a payment already in the ledger reports DUPLICATE even if its account is gone, which is the class-3-honest answer. One test must prove the order.
   - Read the original's runId and postedOn after the row's transaction has rolled back, never inside the aborted transaction.
   - If we do nothing: an extra SELECT per row, and an untested precedence rule.
2. **Add the missing reactor cost to scope.** Add a `services/Dockerfile` COPY line for each new module, or every image build breaks (the Dockerfile comment from NIS-6 says so). In the library poms, exclude the parent's `starter-web` and `actuator`, or confirm that inheriting them does no harm. NIS-19 touches the same shared lines, so land these early. If we do nothing: CI's image build fails on the first push.
3. **Keep the test helpers (`ServiceDatabase`, `TestTokens`) in mock-cis's `src/test` for now.** Extract them into `test-support` when NIS-14 first needs them. Moving test code is an unflagged move, unlike moving the guard. This saves one module, one pom, one Dockerfile line and one shared-file conflict today. If we do nothing: NIS-14 moves about 120 test lines, which is cheap. Steelman: it is the same lane and the next cards, so extracting now costs little too. This is the lowest-ranked change; take it or leave it.

**Growth guard, not a change:** use one pointer-building 422 mapper for both the batch and the address check, preferably from Bean Validation property paths (`payments[3].amount` becomes `/payments/3/amount`), so the field checks are not written twice by hand.

## Deferrals I accept

Each has its "if we do nothing" line:
- `/contact` restricted to the Notification Worker. The contract says "Notification Worker only", but architecture §5 gives all three clients the same `cis.internal` role, so this card cannot tell them apart. If we do nothing: any internal client can read contact data, the same trust boundary §5 already draws. Card it if the Risk steward disagrees.
- An account with no address returns a 500. If we do nothing: it fails visibly, never with wrong data, and the seed cannot reach it.
- Boot's `jwt.audiences` property instead of the hand-built audience validator. Not worth switching: the per-path audience rule is needed anyway. If we do nothing: about 15 lines of our own validator, under test.
- The drive: use NIS-21's realm if it has merged by drive time. Otherwise use the throwaway client. Do not wait for NIS-21. If we do nothing: nothing; the plan already covers both cases.

Housekeeping the plan promises but has not done yet: add the run-id-path-404 criterion to NIS-17, and send the environment variable names to Platform.

## Recommendation

Approve with changes 1 and 2. Change 3 is optional. Build in the order above. Post the 900-line checkpoint.

## What would change my mind

- On change 1: a test showing Postgres raises the FK error before the PK error. In that case keep the pre-check, or catch both and re-read.
- On change 3: if NIS-14 starts in parallel this weekend. Then extract `test-support` now.
- On the band: if the reads alone pass 400 lines. Then the validation approach is the problem, and re-plan before the batch.
