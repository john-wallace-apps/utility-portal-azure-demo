# NIS-43 counsel: Risk steward

2026-12-06, plan v1 at f81ea15, worktree at 362b972. I use the Investigator's corrections as fact (claim 7: bytes ARE read before the name check; claim 17: the processor README is Data's).

## My read

The plan changes no code on a flagged path. It edits the contract's wording, two portal strings and one test's expected cells. The never-exempt class is untouched, step by step:

- **Class 1 (secret), class 2 (authorization):** nothing touched.
- **Class 3 (double post, row with no outcome):** no posting, outcome or idempotency code changes. The new sentences describe guards that exist and have tests (Investigator 1-6). I walked the four ways the new text could lead someone to double-post or drop a row:
  1. *Resume after midnight.* started_at is written once, at the run's INSERT (ON CONFLICT DO NOTHING, then re-read), so every pass judges paid_on by the same date. Rows quarantined in the run are skipped (`PaymentRunService:132-139`). Rows already posted are resent and come back DUPLICATE from this run, so they count as POSTED once (that is already in stage 2). The new wording is true.
  2. *"Rename it and drop it again" for a refused name.* No run row exists and nothing was sent, so a re-drop cannot repeat a posting. If the clerk renames a copy of an old file to a FINISHED file's name, it is a duplicate run and nothing is sent. If they rename it to a fresh name, the same payment_ids come back as CIS DUPLICATE and are quarantined. The ledger's unique key is what holds here, not the wording. The way out is safe.
  3. *An in-file repeat whose first copy the CIS answered ACCOUNT_NOT_FOUND.* Both rows have an outcome, so no row is lost and nothing posted. The repeat may carry a different (good) account_id, so a real payment can sit quarantined until ops acts. That is today's behaviour and outside class 3. The new text ("Duplicate payment ID" plus "Repeats row N") is more honest about it than the old one.
  4. *Changed text.* No stored data holds the texts (reason_text was dropped by NIS-37), so changing them rewrites no history.
- **Class 4 (customer data in logs or events):** a file name is not customer data. The texts and `detail` stay ids-only.

**What cannot be undone:** nothing here. A ratified contract that other lanes build on is the nearest thing, and the plan already deals with it: UI restates the texts, and the portal map is held to the contract by a test.

## The smallest right version (S, as planned), with two wording fixes

1. **Do not promise what the code does not do** (the plan's own rule for implementers). Drop "Nothing is read". Write "nothing is parsed, posted or quarantined" (Investigator 7). And scope the logging promise to "the processor logs only the name's length". The Azure trigger (NIS-29, the Logic App) is not built and may log the blob path (Investigator 8). That is not a class-4 leak, but a contract sentence nobody can check yet is one that will go stale.
2. **Keep the qualifier on the in-file repeat sentence.** Write "a repeat of a row that was SENT is DUPLICATE_PAYMENT_ID whatever the CIS answered", because stage-1 rule 6 already says a repeat of a stage-1-quarantined row is checked on its own and may be sent. Without "sent", the new line contradicts rule 6, and an implementer reading the contract could quarantine a payment that should post.

## Ceremony check

Proving the guard by deletion is two Vitest runs (edit the doc only, then display.ts only). That is cheap and proves the one guard that matters here, so keep it. Nothing else needs adding: no new test in Java, no extra approval beyond John's recorded "3. yes" and UI's agreement. The processor README:26 line ("re-run with the same bytes" for every exit 1) is harmless if left: a bad name is refused again. Data owns that file, so a one-line fix in this PR is fine, and so is leaving it alone. It is not a risk item. The rewrite of the journal header (the shared-file rule) is a process question for the other seats. It carries no risk.

## Slope verdict

Flat. No new holder, no new mechanism, and the contract stops lagging the code.

## Recommendation

Go, with the two wording fixes above. No never-exempt gap is listed under NOT DOING. "Moving a bad-named file aside" (NIS-53/NIS-29) is a retry nuisance, not class 3: nothing is posted or lost.

## What would change my mind

- A Java change creeping in (the plan's own re-plan trigger). Then the flagged-path rules apply in full.
- Evidence that any stored row or event carries the reason text: then the text change would rewrite history.
- The NIS-29 trigger logging a blob path that can hold customer data. That is not this card's concern: raise it on NIS-29.
