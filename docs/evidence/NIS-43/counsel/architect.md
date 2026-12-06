# NIS-43 counsel: Architect

2026-12-06, plan v1 at f81ea15, worktree at 362b972. Uses the Investigator's corrections (claims 7, 16, 17).

## Read

The seam is right and so is the home. payment-file.md is Data's ratified contract. The change is wording that catches the contract up to NIS-19's behaviour, which is already tested. UI's agreement and restatement are on main (7cca34c), so the ratification rule ("its own card, with the same restatement") is met. No ADR is touched. The texts keep one source (the contract table) and one copy (display.ts), and quarantineReasons.test.ts holds the copy equal. I find three problems of shape:

1. **Two "business dates" with one name.** The plan defines "the run's business date" as `started_at` in America/New_York. The contract already uses "business date" for something else: `detail`'s "Already posted YYYY-MM-DD" is "the original posting's business date", which is database.md's `postedOn` (`posted_at` in New York, line 81). After a resume past midnight these differ by a day for the same run. Define the new term once, name it so it cannot be read as `postedOn` ("the run's business date: `payment_run.started_at` (database.md) in America/New_York"), and leave the posting's date as it is.
2. **The file-name rule gets a fifth unbound copy.** `^PAY-[0-9]{8}\.csv$` already lives in `PaymentRunService.FILE_NAME`, `tools/dev/drop-file.sh:29` and `payment.posted.v1.schema.json:21`, and NIS-29's Logic App will add a prefix and suffix filter. No test ties any of them together. The contract is the right home for the rule, because the name is part of the file. The plan should say so ("this contract is the rule; the event schema's `fileName` and the processor match it") and bind the Java constant with a test. The codes already have a parse-the-doc test (`PaymentReasonContractTest`), so this is the same pattern, in Data's path, about 10 lines. Without it, a drift between the processor and the event schema produces events that consumers reject, and nothing catches it until runtime.
3. **The contract describes mechanisms, some of them local-only.** "The local watcher never picks such a file", "exit 1" and "the name is not logged" are things the processor and the trigger do, not things the file must be. In Azure (ADR-006) the entry point is NIS-29's Logic App, whose filter and logging do not exist yet (Investigator claim 8). "Nothing is read" is also wrong (claim 7). The contract already defers like this ("How a duplicate run is reported is NIS-19's"). Write the outcome only: the file is refused before a run exists; nothing is parsed, posted or quarantined; no run appears to ops; the way out is to rename the file and drop it again. Leave the exit code and the logging to services/payment-processor/README.md, which is the processor's own seam doc ("Exit codes (the seam with the watcher and NIS-29's Azure job)").

**Frame challenge.** I tried two other shapes:
- **Generate display.ts from the contract table.** Generated beats hand-copied, but the copy is six strings held by a failing test, and a generator costs more than the drift it prevents. The frame holds for the texts.
- **Make the event schema the home of the file-name rule**, since it is machine-readable. I rejected it: the schema describes the event, and the name rule belongs to the file. The frame holds there too, but only with the binding in item 2. Without it, the card writes knowledge down a fifth time instead of giving it a home.

## Smallest right version (S, about 4 portal lines plus about 10 test lines, plus prose)

The plan as written, plus:
- (a) the distinct name for the run's business date (item 1);
- (b) the file-name section stating outcomes, not mechanisms (item 3);
- (c) a statement that the contract is the rule's home, with a Java test asserting `FILE_NAME` equals the contract's regex and the schema's pattern (item 2).

Two small fixes ride along, because both files are already being edited and each states knowledge wrongly:
- `quarantineReasons.test.ts:7-8` says "Three places hold the six texts", which has been false since NIS-37. It is UI's file, and the edit is covered by UI's agreement on the same file set if UI confirms.
- `services/payment-processor/README.md:26` belongs to **Data**, not Services (claim 17). The plan's reason for not doing it falls away; it is one line in this lane's own path. A bad name is not fixed by re-running "with the same bytes".

For the journal fix, append a correction line instead of rewriting the NIS-37 header. lanes.md:18 says shared files are appended to, never rewritten.

## Slope

Flat to downhill. The card removes a lag and adds no new holder. With (c) it also gives the file-name rule a home and a guard. Without (c), the slope tilts slightly the wrong way: one more prose copy of a regex that four places already hold.

## Recommendation (ranked)

1. Item 1: name the run's business date so it cannot be confused with `postedOn`. This is prose only, and it is the one that could mislead a reader of the contract.
2. Item 3: write outcomes in the contract, keep the exit code and logging in the processor README, and fix README:26 there.
3. Item 2: state that the contract is the home of the rule and add the binding test. If the Pragmatist wants this out, record it as a gap: "if we do nothing: the five copies of the name rule can drift silently; a drift shows up as rejected events at runtime".

## What would change my mind

- On item 2: an existing test that already ties `FILE_NAME` to the schema. I found none (`git grep` over services, tools, contracts and local).
- On item 3: a lane or the Azure trigger reading exit codes from this contract rather than from the processor README. The README calls itself that seam.
