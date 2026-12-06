# NIS-43 counsel: Pragmatist

2026-12-06, plan v1 at f81ea15. This uses the Investigator's corrections (claims 7, 16 and 17, and the shared-file rule).

## My read

The plan is already about as small as it can be. It changes wording only, with no Java behaviour change. It drops the card's "255 characters" rule, because the pattern fixes the length at 16 (Investigator claim 5). That is the right cut. The guard tests already exist, and proving them by deletion takes two Vitest runs. The size band holds: S, about 4 portal code lines, roughly 15-25 lines of contract prose, plus a journal entry. In all, well under 50 lines. The re-plan trigger is set (any Java behaviour change, or more than 20 code lines).

**Where it will grow.** The code will not grow. The time goes in two loops: (a) waiting for UI to restate the texts and agree to the portal edit, and (b) review rounds that polish prose. Each wording fix invites another wording fix. Calendar: today is Sunday, the end-to-end-locally day, and the card is labelled `later-ok`. It fits Sunday only if it costs about an hour of Data's time and blocks nothing on the end-to-end path. So: Data makes the 4-line portal edit on this branch, with UI's written agreement on the card. That avoids waiting for UI to build. Treat review findings on prose style as "later", not FIX NOW, unless a sentence says something the code does not do.

## The smallest version that is right, with 3 changes ranked

1. **Make each contract sentence true to the code (correctness, not scope).** "Nothing is read" is wrong: both job paths read the bytes before the name check (`PaymentPass.java:41`). Change it to "Nothing is parsed, posted or quarantined". Likewise, "the name is not logged" holds only for the processor. The Azure trigger (NIS-29, the Logic App) is not built yet. Scope the sentence to "the processor logs only the name's length". This is two clauses. Without the fix, the contract promises something the code does not do, which the plan itself forbids.
2. **Journal: append a correction instead of rewriting the old NIS-37 header.** `lanes.md:18-19` says shared files are appended to, never rewritten. Put one line in this card's journal entry: "Correction: the NIS-37 entry dated 01:47 started at 10:06 (d8ae31f)." The cost is the same, and it keeps the shared rule. If we do nothing to the old line: it stays wrong, but the correction sits next to it in the same file.
3. **Fix `services/payment-processor/README.md:26` in this PR; do not send it to Services as a note.** Investigator claim 17: the file is Data's, not Services'. The line tells ops to "re-run with the same bytes" for every exit 1. For a bad file name, that contradicts the rule this card writes down ("rename it and drop it again"). It is one sentence in Data's own lane. Writing the note to Services would cost more than the fix. If we do nothing: ops re-runs a bad name, and it is refused again (harmless, but the two docs disagree).

**Optional, only if UI agrees while it is in the area anyway:** the stale "Three places hold the six texts" comment (`quarantineReasons.test.ts:7-8`). If we do nothing: a misleading comment in a test. That is fine to leave.

## NOT DOING: the deferrals check out

- **Moving a bad-named file aside.** That belongs to NIS-53 (watcher: stop retrying files that can never finish) and NIS-29 (the Azure trigger). Correctly deferred; this card does not build across those cards.
- **Changing the design mock.** Correct the reason: the mock is not in the repo at `docs/design`. It is John's private claude.ai artifact (claim 16). The decision stands: if we do nothing, a picture says "already posted", and no code holds that text.
- **Out of scope here:** NIS-56 (Services: one constant for the America/New_York zone) and NIS-41 (Later: CIS contract wording, the 1-255 fileName rule). Neither should be pulled into this card.

## Slope verdict

Flat. The card adds no holder. The contract becomes the single statement of two rules the code already applies, and the copy in the portal stays under test. A senior developer racing to the goal would do this now only because it is this cheap. Keep it that cheap.

## Recommendation

Go with plan v1, plus changes 1-3 (about 5 more lines). Data makes the portal edit with UI's agreement. Hold review to sentence-versus-code accuracy.

## What would change my mind

- If UI's restatement or agreement cannot come today, park the card behind the end-to-end work. It is `later-ok`. If we do nothing for a day: the contract lags safe behaviour, and ops reads "already posted" on a row that never posted.
- If the deletion proof shows `quarantineReasons.test.ts` does not fail as expected, fixing the guard is in scope, because the payment contract is never-exempt-adjacent and a missing test is debt, not deferral.
