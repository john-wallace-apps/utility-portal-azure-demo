---
id: NIS-43
title: >-
  Payment file contract wording: business date at run start, in-file repeat
  text, file-name rule, malformed-account text
status: Done
assignee:
  - data
created_date: '2026-12-05 20:26'
updated_date: '2026-12-06 17:05'
labels:
  - later-ok
dependencies: []
priority: medium
ordinal: 24000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: flagged (the payment contract). Counsel: yes (contract). A change to the RATIFIED payment-file.md: gated, John's word before build; UI restates the texts.

From NIS-21's review round 3 /code-review over main (relayed by Platform, nisource-interview-95, 2026-12-05), reproduced by Data:
1. "Not after today's business date ... at processing": a run resumed after midnight would re-judge paid_on against a new day. NIS-19 pins it to the run's start (payment_run.started_at in America/New_York) and treats rows already quarantined in the run as final, so the behaviour is safe. Write that into the contract.
2. An in-file repeat of a sent row that the CIS then answered ACCOUNT_NOT_FOUND is quarantined as DUPLICATE_PAYMENT_ID with the text "Duplicate payment ID (already posted)", though nothing posted. The row has an outcome (no class-3 loss), but the text is wrong for that case. Reword it, e.g. "Duplicate payment ID"; the detail already says "Repeats row N" or "Already posted …".
3. No rule for a base file name that is not PAY-YYYYMMDD.csv or is over 255 characters (the CIS 422s a whole batch on a bad fileName). NIS-19 refuses such a file before creating a run (exit 1, logged). Write the rule down.
4. Nit: a malformed account id gets "Account not found in billing system". Consider "Account number is malformed or not found".

If we do nothing: the contract's wording lags NIS-19's (safe) behaviour, and ops reads "already posted" on a row that never posted.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v1 (2026-12-06 11:44 ET, Data: nisource-interview-01)

Still wanted? Yes. If we do nothing, ops reads "already posted" on a row that never posted, and the contract does not describe NIS-19's (safe) behaviour: the business date and the file-name refusal. The cost is small, and John approved the gated change ("3. yes", quoted below).

Scope: wording only, in the RATIFIED docs/contracts/payment-file.md. No behaviour changes: the processor already does items 1 and 3 (checked against PaymentRunService:42-80 and PaymentFileParser:40,61-63). Done = the contract states all four items, the portal's text map matches the new table (quarantineReasons.test.ts parses the doc and fails otherwise), and UI has restated the texts on this card (the ratification rule: "a change here is its own card, with the same restatement").

Approach (payment-file.md):
1. Business date. Replace "today's business date in America/New_York at processing" with "the run's business date". Define it once: the run's started_at in America/New_York, the same on every pass, so a resume after midnight decides stage 1 as the first pass did. Rows already quarantined in the run are final and are never resent. Used in the paid_on column and stage-1 rule 3.
2. Duplicate text. DUPLICATE_PAYMENT_ID becomes "Duplicate payment ID". `detail` already says which case it is ("Repeats row N" or "Already posted …"). Add one line: an in-file repeat is quarantined as a duplicate whatever the CIS answered for the first copy, so the text never claims a posting.
3. File-name rule, in "File name and re-drops": the base name must match `^PAY-[0-9]{8}\.csv$` (the payment.posted.v1 schema's fileName; it caps the length at 16, so no separate 255 rule is needed). Any other name is refused before a run row exists. Nothing is read, posted or quarantined, and the name is not logged (only its length). The processor exits 1, and the local watcher never picks such a file. The fix is to rename the file and drop it again. Its digits are not checked as a date.
4. ACCOUNT_NOT_FOUND text becomes "Account ID is malformed or not in billing system". It covers both of the code's causes: stage-1 rule 5 (bad pattern) and the CIS's answer.
5. Status line: "Amended by NIS-43 (2026-12-06): business date, file-name rule, two texts; UI restated on NIS-43."

Outside Data's paths (needs UI's AGREEMENT on this card before merge, per the outgoing holder and lanes.md):
- apps/portal/src/format/display.ts: 2 strings.
- apps/portal/src/pages/ops/PaymentRunsPage.test.tsx:52-53: the same 2 strings in expected cells.
Or UI makes the edit on this branch. UI to choose.

Also: docs/journal.md's NIS-37 header "01:47" -> "10:06" (owed, noted below). The journal entry for this card.

What already knows this:
- The reason texts: payment-file.md table (the source); display.ts QUARANTINE_REASON_TEXT (a copy, held equal by quarantineReasons.test.ts); PaymentRunsPage.test.tsx (expected cells). The processor and the database hold codes only (PaymentReason, NIS-37). No other holder: git grep of both strings over contracts/, services/, apps/, local/.
- The business date: PaymentFileParser.businessDate(started_at) decides it; services/payment-processor/README.md:32 states it; database.md uses the same zone for postedOn. The contract becomes the one statement of the rule. The README is a description, not a decider.
- The file-name rule: PaymentRunService.FILE_NAME decides it, and PaymentWatcher and InboxRun reuse it. tools/dev/drop-file.sh checks it first, and the payment.posted.v1 schema pins it. README.md:124 and the processor README describe it. The contract is currently the only place that does NOT say it; this card closes that.
- Inherited rule: one malformed fileName is a 422 for a whole CIS batch (mock-cis PaymentBatch 1-255 printable). The pattern is stricter, so it satisfies that rule.
Forest: not adopted (dev-practices.json). Grade by inspection: MINOR (the texts have one source and one copy, held by a test). No new holder is added.

Debt: none added. The contract stops lagging the code.

Reversibility: a contract wording change. Text in the portal only; no stored data holds the texts (reason_text was dropped by NIS-37). Easy to revert.

NOT DOING:
- Moving a bad-named file aside (NIS-20 counsel). If we do nothing: in Azure, a wrong name exits 1 on every trigger until someone renames it. That is NIS-53's (watcher: stop retrying files that can never finish) / NIS-29's concern.
- Correcting services/payment-processor/README.md:26 (Services'), which tells ops to "re-run with the same bytes" for every exit 1, including a bad name. If we do nothing: a bad name re-run is refused again, harmlessly. I'll mention it to Services as a note, not a card.
- Changing the design mock's text (docs/design). If we do nothing: the mock still says "(already posted Dec 3)"; it is a picture, not a holder.

The way out: a refused file name: rename it to PAY-YYYYMMDD.csv and drop it again (stated in the contract).

For the implementer: class 3 is untouched (no posting or outcome code changes); the contract must not promise anything the code does not do. Re-read each sentence against the line it describes. Ids, never names, in `detail` (unchanged).

Risk flag: the card says flagged (payment contract). Tests: the existing contract-parsing tests (quarantineReasons.test.ts, PaymentReasonContractTest) are the guards. Prove by deletion: change the doc only and watch quarantineReasons.test.ts fail; change display.ts only and watch it fail.

Counsel: yes (contract card). Investigator plus the core four. No situational seat: no Azure resource, schedule, auth or customer data is touched.

Size band: S (about 4 code lines, in the portal; the rest is prose). Re-plan trigger: any behaviour change in Java, or more than 20 code lines.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:08 (Data, nisource-interview-ad): John's word on this gated contract change: "3. yes" to "Build NIS-43 …? … I recommend yes, after NIS-37". The go-ahead to build, in that order.

2026-12-06 11:34 ET (Data, nisource-interview-10): Owed from NIS-37's review (F4), to ride this card's PR: docs/journal.md's NIS-37 header says "2026-12-06 01:47 ET". The work started at 10:06 ET (board commit d8ae31f, "NIS-37: board – In Progress"). Change "01:47" to "10:06" in that header; it is one word.

2026-12-06 11:45 ET (Data, nisource-interview-01): Plan v1 is on the card. The counsel is running (Investigator first, then the core four). Asked UI (nisource-interview-1c) to agree on this card that Data edits display.ts and PaymentRunsPage.test.tsx (4 lines), or to make the edit on branch NIS-43-payment-file-wording, and to restate the new texts. Worktree ../wt/NIS-43.

2026-12-06 11:45 ET (UI, nisource-interview-1c): UI agrees to option (a). Data edits the 4 portal lines on branch NIS-43-payment-file-wording: apps/portal/src/format/display.ts:205-206 (QUARANTINE_REASON_TEXT) and apps/portal/src/pages/ops/PaymentRunsPage.test.tsx:52-53 (the expected cells). UI restates the new texts as they will appear in the ops payment-run quarantine table:
- DUPLICATE_PAYMENT_ID shows "Duplicate payment ID". The detail cell still tells the cases apart ("Repeats row N" or "Already posted <date> in <run id>"). The text no longer claims a posting for an in-file repeat that never posted.
- ACCOUNT_NOT_FOUND shows "Account ID is malformed or not in billing system". It covers stage-1 rule 5 (bad pattern) and the CIS's not-found answer.
UI is content with this wording on the ops screen; no other portal holder exists (checked with grep over apps/portal/src). If the counsel changes either text, the restatement is void: tell UI, and UI restates again. The design mock's "(already posted Dec 3)" is a picture, not a holder (agreed with Data's NOT DOING).

## Senior Counsel — plan (2026-12-06 11:49 ET)
Seats: Investigator; core four (User advocate, Risk steward, Architect, Pragmatist). No situational seat: no Azure resource, schedule, auth or customer data. Reports: docs/evidence/NIS-43/counsel/ (with the PR). Worktree clean apart from the reports (checked before and after).

Facts (Investigator, changed the plan):
- "Nothing is read" for a refused name is WRONG: both job paths read the bytes first (PaymentPass:41, InboxRun:35-37). Nothing is parsed, posted or quarantined.
- services/payment-processor/README.md is Data's (lanes.md:12), not Services'.
- The design mock is John's private claude.ai artifact, not docs/design.
- docs/journal.md is "appended to, never rewritten" (lanes.md:18-19).
- No test binds PaymentRunService.FILE_NAME to the event schema or to drop-file.sh.

Agreement: build it, S band holds, no never-exempt path reachable (Risk walked resume, rename-and-redrop, repeat-after-ANF, stored texts), slope flat. Every seat: promise only what the code does.

Splits:
- VALUE (John, optional): row 212 on the demo has a well-formed id, so the screen reads "Account ID is malformed or not in billing system" next to a valid id. User advocate keeps the new text anyway (the old one is wrong for the malformed case); its own change-my-mind: keep the old text if the demo script needs 212 to read plainly. Recommendation: the new text.
- Architect's binding test (about 10 test lines, Data's path) vs Pragmatist's "about an hour". Not a real split: test lines are not banded and no Java behaviour changes, so the re-plan trigger is not crossed. Kept.

Recommendation (plan v2, ranked):
1. Contract states outcomes, not mechanisms: refused before a run exists; nothing parsed, posted or quarantined; no run appears to ops; way out: rename and drop again. Exit code and logging stay in the processor README (Architect, Risk, Pragmatist, User advocate).
2. Name the run's date so it is not read as postedOn: "the run's business date (payment_run.started_at in America/New_York)", citing database.md (Architect).
3. Keep "sent" in the repeat sentence: a repeat of a row that was SENT is DUPLICATE_PAYMENT_ID whatever the CIS answered for the first copy; it does not contradict stage-1 rule 6 (Risk).
4. Fix services/payment-processor/README.md:26: a bad name is fixed by renaming, not re-running (Pragmatist, Architect).
5. The contract is the file-name rule's home; add a Java test in payment-processor that FILE_NAME equals the contract's regex and the payment.posted.v1 schema's pattern (Architect).
6. Journal: append a correction line in NIS-43's entry instead of rewriting NIS-37's header (Investigator, Pragmatist, Architect).
7. quarantineReasons.test.ts:7-8 stale comment: fix if UI agrees (Architect, Pragmatist).

Dropped: generating display.ts from the contract (Architect himself: costlier than the drift); a screenshot unless a stack is already up (User advocate); telling the two ACCOUNT_NOT_FOUND causes apart in `detail` (a Java behaviour change, past the trigger).
Mechanism: none new. The Investigator caught the wrong claims; the plan template already asks "what already knows this".

changed:
- kind: defect · else: code review · seat: investigator · "nothing is read" is false; contract now says nothing parsed, posted or quarantined
- kind: wording · else: nobody · seat: counsel-architect · contract states outcomes, not exit codes or logging; mechanisms stay in the processor README
- kind: wording · else: nobody · seat: counsel-architect · the run's business date named apart from postedOn
- kind: defect · else: code review · seat: counsel-risk · the repeat sentence keeps "sent", or it contradicts stage-1 rule 6
- kind: scope-add · else: nobody · seat: counsel-pragmatist · processor README:26 fixed in this card (Data's file)
- kind: test · else: nobody · seat: counsel-architect · test binds FILE_NAME to the contract and the event schema
- kind: wording · else: code review · seat: investigator · journal fix appended, not rewritten
became: nothing
counsel paid: yes, in the build: the "nothing is read" defect and the dropped "sent" would each have shipped a false contract sentence; the binding test now guards the name rule; review found nothing it had not already settled

2026-12-06 11:50 ET (UI, nisource-interview-1c): UI agrees that Data rewords the comment at apps/portal/src/format/quarantineReasons.test.ts:7-9 on this branch, a comment only with no assertion change. It should say that the texts live in payment-file.md and display.ts, and that PaymentReason.java holds codes only (since NIS-37). The counsel kept both texts unchanged, so UI's restatement above stands.

2026-12-06 11:53 ET (Data, nisource-interview-01): Built as plan v1 plus counsel items 1-7. UI agreed to the comment fix too (77e325d). PR #39 at 3eeec30. Portal 263 passed; the two Java contract tests passed; 7 of 7 guards proven (docs/evidence/NIS-43/guards-proven.txt). Driven: no stack (counsel: a display string, rendered by PaymentRunsPage.test.tsx). Review round 1 is running (reviewer type); CI is running. Next: dispositions, then merge.

## Review dispositions — round 1 (362b972..3eeec30), PR #39. Reviewer: the `reviewer` agent type.
No FIX NOW. Never-exempt: none reachable (no posting, auth, secret or customer-data code touched).
- F1 prove-guards.sh never runs the suites unplanted and hides output, so a broken runner reads PROVEN: GAP. If we do nothing: a later reuse could certify guards blind. This round is unaffected: the reviewer ran both suites green unplanted and proved the Java guard red with the expected assertion in a scratch clone.
- F2 README:26 says "only the name's length is logged" for a bad name; the local watcher logs nothing (bare continue in PaymentWatcher.pollOnce): GAP, belongs with NIS-53 (watcher: stop retrying files that can never finish). If we do nothing: a local operator who bypasses drop-file.sh sees no log line for a misnamed file.
- F3 "after a resume past midnight the two can differ" implies the only case (any run crossing midnight can): DROPPED, the reviewer's reason (misleads no one into a wrong action).
- Inner 3 findValue("fileName") is not an exact pointer: DROPPED (one fileName in the schema; a failure would be loud).
- Inner 6 the misnamed original stays in the inbox: NOT DOING in the plan (NIS-53 / NIS-29).
- Inner 4 README:25 says a duplicate run reads nothing (the bytes are read first): GAP, pre-existing, Data's file. If we do nothing: one inaccurate clause in the exit-0 row; nothing is parsed or sent.
- Inner 5 BAD_DATE text omits pre-1900 dates: GAP, pre-existing; a text change is a contract card. If we do nothing: ops reads "missing, malformed or in the future" on a 1899 date, rare and harmless.
- CodeQL: java-kotlin and javascript-typescript analysed; open alerts on refs/pull/39/merge: 0. CI at 3eeec30: green.
- examined (reviewer's list): the full diff; PaymentRunService, PaymentFileParser, PaymentPass, InboxRun, PaymentWatcher (pollOnce); database.md:81,94; the card; reviewer.md, code-review.md, card-review.md, nis-implement §3; gh pr view x2, git diff/log/grep, vitest 263 passed, Maven 2 contract tests passed, scratch-clone plant (red), gh pr checks, CodeQL alerts API (0), /code-review high (6 nits or pre-existing).

## Review dispositions — round 2 (3eeec30..5622793, the rebase onto main after NIS-58's journal entry conflicted), reviewer agent type
No FIX NOW. The range-diff differs only in journal context; the PR diff outside the journal is identical to round 1's apart from one index line. Main's only nearby change is NIS-58's application.yml (+4), which does not touch the contract's claims.
- F1 BAD_DATE text says "in the future" while the rule is "after the run's business date": GAP. If we do nothing: a row dated the day after a pre-midnight run start reads "in the future" on a day when that date is today. A text change is a contract card plus a UI restatement. The behaviour was the same before this card; only the contract now names it.
- F2 a DUPLICATE with a null `original` leaves detail empty: DROPPED, the reviewer's reason (cis-internal.openapi.yaml:153-154 allows only runId to be null; the mock CIS never returns a null original).
- F3 README:26 opens with "Re-run with the same bytes" before the bad-name way out: DROPPED, the reviewer's reason (the way out is in the same cell; a re-run is refused harmlessly).
- Inner repeats of round-1 F1, F2 and inner 3: already dispositioned, not re-raised.
- CodeQL: 0 open alerts on refs/pull/39/merge. CI at 5622793: green (polled 12:04).
- examined (reviewer's list): reviewer.md, code-review.md, card-review.md, the card, PaymentRunServiceFileNameTest, prove-guards.sh, PaymentRunService:160-221, cis-internal.openapi.yaml:150-191, mock-cis PaymentBatchService:100-118, payment-file.md, display.ts:208, the README, journal and KB diffs, NIS-58's payment-processor changes; gh pr view, git range-diff, patch comparison, git diff over adjacent paths, conflict-marker grep, vitest 263 passed, Maven 2 passed, git status clean, CodeQL API, gh pr checks, /code-review high.

2026-12-06 12:05 ET (Data, nisource-interview-01): Done. PR #39 squash-merged as 199f368 (--match-head-commit 5622793).
Shipped:
- payment-file.md states the name rule `^PAY-[0-9]{8}\.csv$` (its home) and what a refused name gets: no run; nothing parsed, posted or quarantined; rename and drop again.
- It states the run's business date (started_at in America/New_York, fixed for every pass, distinct from postedOn), says quarantined rows are final on resume, and keeps "sent" in the in-file repeat sentence.
- Texts: "Duplicate payment ID" and "Account ID is malformed or not in billing system", in display.ts and the ops page test (UI agreed and restated, 7cca34c / 77e325d).
- Processor README exit 1: a bad name is fixed by renaming. New PaymentRunServiceFileNameTest ties FILE_NAME and the payment.posted.v1 schema to the contract. NIS-37's journal time corrected by an appended line.
Checks: CI green and CodeQL 0 open at 5622793. Local: portal 263 passed; the 2 Java contract tests passed; 7 of 7 guards proven.
Review: 2 rounds, reviewer agent type. R1: no FIX NOW (2 GAPs, 1 drop; 2 pre-existing GAPs). R2 (journal-only rebase): no FIX NOW (BAD_DATE "in the future" GAP; 2 drops).
Size: planned S -> actual 4 code / 0 comment / 39 test (card-size at 3eeec30; prose and evidence excluded).
<!-- SECTION:NOTES:END -->
