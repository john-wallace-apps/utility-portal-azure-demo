# NIS-43 counsel: User advocate

2026-12-06, plan v1 at f81ea15, using the Investigator's corrections. I stand for the ops clerk (the one person who reads these texts), the customer (nothing here reaches them), and the demo audience.

## My read

**Is it the next thing?** Yes, and it is cheap. John said "3. yes" (card note 00:08). Data has no other ready card (`ready.sh Data` prints nothing today), and the change is about 4 portal lines plus contract prose. It does not hold up Sunday night's local end to end. The bigger reason is that it **improves something the demo shows**: the live drop `PAY-20261204.csv` puts row 877 (DUPLICATE_PAYMENT_ID) on the ops screen. The cell currently reads "Duplicate payment ID (already posted)" with "Already posted 2026-12-03 in <runId>" under it in grey (PaymentRunsPage.tsx:149-150), so it says "already posted" twice. After the change it reads "Duplicate payment ID" above "Already posted 2026-12-03 …": once, and the detail line carries the fact. For the case the card was raised for (an in-file repeat of a row the CIS refused), the clerk no longer reads "already posted" on a payment that never posted. That case is an error that would cost a clerk's trust. It is not in the demo file.

**ACCOUNT_NOT_FOUND text.** The plan's "Account ID is malformed or not in billing system" is honest, but on screen it **hedges**. The demo's only ACCOUNT_NOT_FOUND row is 212 (`0000-9981-02`), which is well formed, so the audience sees "malformed or…" next to an id that plainly is not malformed. I still recommend the plan's text over the old one:
- The old text is wrong for the stage-1 cause. A clerk who reads "not found" goes looking for an account when the real fault is the bank's file.
- The word "malformed" already appears in BAD_DATE and BAD_ROW, and "Account ID" matches "payment ID", so the vocabulary stays consistent. (The card's own suggestion said "Account number". The plan's "Account ID" is better: the screen and the other texts say ID.)
- It gives the presenter a good line about row 212: "malformed ids are caught before sending, because one bad id is a 422 for the whole CIS batch."

To separate the two causes properly, `detail` would need text (for example "Malformed account ID") on the stage-1 case. That is a Java behaviour change and trips the plan's re-plan trigger. Not now. If we do nothing: the clerk reads one text that covers two causes, which is accurate.

**File-name rule.** No clerk or audience member sees it. A refused file never reaches the ops screen (the Investigator noted NIS-53's "never shown to the clerk"). The demo is safe because `tools/dev/drop-file.sh` checks the name first, so a typo in a live drop fails loudly in the presenter's terminal rather than silently on screen. The plan's "rename it and drop it again" is the right way out to write down. Use the Investigator's correction (claim 7): the contract should say "nothing is parsed, posted or quarantined", not "nothing is read".

**Business date.** It cannot be seen in the demo. Writing it down is correct and costs nothing on screen.

**Embarrassment check:** no real utility, no customer data, no new screen state. The texts stay in the portal only. A code the portal does not know still shows as itself (display.ts `quarantineReasonText`), so a missed map entry can never show a blank cell.

## Smallest right version (about 4 code lines plus prose, as planned)

The plan as written, with three adjustments:
1. "Nothing is read" becomes "nothing is parsed, posted or quarantined" (Investigator claim 7).
2. UI's restatement of the two new texts on the card before merge. The ratification rule requires it, and UI has agreed (board 7cca34c). The restatement is the clerk-facing check, so UI should read them as the clerk would, not only diff them.
3. Evidence: the updated expected cells in `PaymentRunsPage.test.tsx:52-53` are enough for a display-only text change. Add a screenshot of the quarantine table only if a stack is already up. Do not start one for this.

## Slope

Flat to downward. It removes a false claim from a screen the demo shows and closes a contract gap. It adds no holder and no mechanism.

## Recommendation

Build as planned with adjustments 1-3. Keep "Account ID is malformed or not in billing system".

## What would change my mind

- If John or the demo script leans on row 212 as "the account isn't in the billing system" and wants that line to stand alone on screen, keep the old ACCOUNT_NOT_FOUND text for the demo and record the stage-1 case as a gap. If we do nothing then: a malformed id reads "not found", which is rare and the bank's fault.
- If Data's queue gained a card on the Sunday-night end-to-end path before this merges, that card goes first, because this one is labelled later-ok.
