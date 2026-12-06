# NIS-13 counsel: Pragmatist

Plan at 348efea, read 2026-12-05 about 21:45 ET. I use the Investigator's corrections. I checked the design file myself (scratchpad copy of Admin.dc.html).

## My read

The plan is the right size and builds only what the card asks for. It does not cross into another lane: the read endpoints belong to NIS-17 (Mock CIS, Services), and the plan uses MSW against the ratified examples. The card is labelled "sun" and is being planned on Saturday night, so it is ahead of the calendar. The real risk to the date is not the code. It is the carried live ops landing check, which waits on NIS-14 (`/me`, In Progress). If we leave that as an open "ask John when the PR is ready", the card can sit unmerged and block NIS-30 (prove it on Azure) on Monday.

## Smallest version that is right (about 250 to 300 code lines, not 200)

Keep everything in the plan's scope. These are the one-line decisions it still needs. None of them is new scope:
1. **LAST RUN shows "2:06 AM", not the design's "2:07 AM".** The design rounds the finish time (07:06:43Z). Intl truncates it. The examples are the ratified contract's, and changing them is a gated contract card. Assert 2:06 in the test, and note in the PR that the one-minute difference from the design is accepted. If we do nothing: the screenshot is a minute off the artboard, and nobody watching the demo will notice.
2. **Tiles come from the newest run that has `finishedAt`.** A RUNNING run still appears in the table with a chip. A REJECTED newest run shows em dashes in the tiles. That is one `find` and no extra panel. It matters for NIS-30, which drops a file and may catch it while it is RUNNING.
3. **Treat null `rowsQuarantined`, `accountId` and `amountRaw` as an em dash.** Treat null quarantine counts as 0 when picking the run. For an unknown reason code, show the raw code (NIS-7's inherited rule: `TEXT[code] ?? code`, one expression).
4. **Format ROW as "1,503", as the design does.** Use the default `limit` (no parameter). "Bad header" stays a portal-only chip text, as the design draws it. No contract home is needed for a chip label.

**Size honesty.** The page will grow once it has five data states across three panels, plus null handling. Expect page 170 to 200, display 50, queries 20. The M band holds, and the re-plan trigger at 400 is set correctly. I would not lower it.

## Slope verdict

Acceptable. The quarantine texts now live in three places (payment-file.md, PaymentReason.java and the portal map; the Investigator corrected "second" to "third"). The plan's parsing test handles this correctly at about 20 lines. It should reuse the regex PaymentReasonContractTest already uses, so both copies are checked against the doc in the same way. The real fix would be for the API to expose `reason_text`, which payment_ops already stores (NOT NULL). That is a contract change and a gated card. If we do nothing: three checked copies, and two tests catch any drift. Record this as a gap. Do not do it now.

## Recommendation (ranked)

1. **Decide the live ops landing check now, in the plan, instead of at PR time.** The plan should not hold this card for it. The check only needs NIS-14 (with Keycloak and NIS-21 Done). It does not need NIS-17: the console heading proves the landing even if the panels show errors. My proposal: merge NIS-13 on its own Definition of Done. The check then runs whenever NIS-14 merges, written up as an evidence note on NIS-13 or carried into NIS-30. This needs John's word, because he gave this card the check ("2. yes"). The synthesis should ask him now: "Merge NIS-13 without the live ops sign-in if NIS-14 isn't in, and do the check when it lands? Recommend yes: holding a display card blocks NIS-30 for a check that tests NIS-14's work." If we do nothing: the card may wait on another lane overnight into Sunday.
2. **Do not fix `settle()` in guard.test.tsx.** Copy NIS-12's pinned-test pattern as it is. NIS-49 (portal follow-ups, queued behind this card) replaces `settle()` across the file. Fixing it here is a "while I was here" change and would collide with NIS-49's work.
3. **Add the four one-liners above to the plan** so the builder does not stop to re-plan halfway through.

Never-exempt check: class 2 (the ops route stays in the ops section, with a pinned literal-path test and proof by deletion) and class 4 (show `accountId` raw to ops only and never log it) are both kept in full. I trim neither.

## What would change my mind

- If NIS-14 merges before this PR is ready, recommendation 1 does not apply: just do the check in the card.
- If the design's "2:07" turns out to be deliberate (it shows finish time rounded up), then a rounding helper is about 3 lines and I would accept it. But that adds behaviour to match a mock-up, and I would still choose 2:06.
- If the Compliance seat finds that the `detail` uuid needs masking for ops, that is their call, not a size question.
