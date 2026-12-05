# NIS-7 counsel: Risk steward

Inputs: the NIS-7 plan and payment-file.md draft at 98ea3da, the Investigator's report, origin/main
(fetched 2026-12-05): `contracts/cis-internal.openapi.yaml` postPaymentsBatch, database.md "Re-drops
and crashes" (lines 102-104), and the NIS-19 card notes.

## My read

This card writes no posting code, but it writes the rules the posting code obeys. The thing here that
cannot be undone is the **contract text**: NIS-19 parses by it and NIS-13 shows it, and the batch API
(NIS-4, ratified) already points at payment-file.md for the in-file duplicate rule. The sample files
are cheap to regenerate. So the rigour goes on two sentences in the contract, not on the generator.
No secret is involved (class 1), and nothing touches auth (class 2). Class 4 is clean: the files hold
ids and amounts only, and `detail` holds ids and dates.

## Findings (class 3, so they go to John: fix here or card at high)

**F1. The precedence order cannot be implemented without risking a row with a false outcome.**
The plan puts ACCOUNT_NOT_FOUND before DUPLICATE_PAYMENT_ID. But the processor cannot read `cis`. It
only learns ACCOUNT_NOT_FOUND from the CIS's batch reply, and the batch contract says the caller
removes in-file repeats *before* batching. Walk through what a faithful implementer does:
1. To apply the plan's order, NIS-19 sends an in-file repeat so it can learn its account status.
2. The repeat lands in a later 500-row chunk, and the CIS returns DUPLICATE with `original.runId` =
   this run.
3. The batch contract says that answer is a lost-response resend, so the processor counts it POSTED.
4. Result: `rows_posted` and `amount_posted` count the payment twice, while the ledger holds it once.
   If the repeat's amount differs, that row's money is recorded as posted but never was. That is a
   row without a true outcome. The count CHECK still passes, because the counts add up.
(If both copies land in the same chunk, the whole chunk gets a 422 instead.)
**Fix, in this card (prose only):** split the order by who decides.
- Local checks first: BAD_ROW → BAD_AMOUNT → BAD_DATE → BAD_METHOD, plus a malformed account id
  (which must never be sent, because a malformed row gets a 422 for the whole batch).
- Then the in-file DUPLICATE_PAYMENT_ID check.
- Then whatever the CIS answers: ACCOUNT_NOT_FOUND, or DUPLICATE against the ledger.

**F2. The in-file duplicate rule silently reverses a class-3 decision.** The plan says "the first
occurrence is processed; each later one is DUPLICATE". NIS-19 note (1) records NIS-4 review round 2
(class 3): compare only against the first occurrence actually **sent**. A repeat after a quarantined
first copy is sent, and an in-file repeat's `detail` never says "already posted" (Investigator #14).
Under the plan's wording, a valid payment that follows a typo'd copy is quarantined with a false
"already posted". No double posting, but the money is held back and ops is misled. **Fix:** adopt the
NIS-19 wording word for word. The duplicate `detail` format then has two cases: "already posted
<date> in run <id>" for a ledger duplicate, and "repeat of row <n>" for an in-file one. That also
answers UI's request (04649b9) without promising a date that does not exist.

**F3. "A file name already processed is reported as a duplicate run" contradicts database.md.**
database.md says only a *finished* run is a duplicate run, and a run left RUNNING by a crash is
resumed under the same `run_id`. If NIS-19 reads the contract literally, here is what happens: a
crash leaves the run RUNNING, the re-drop is refused, and the rows not yet processed never get an
outcome. NIS-19 AC #3 makes this unlikely, but the contract is the parser's source. The plan's NOT
DOING defers "duplicate-run reporting" to NIS-19, and that is fine for *how* it is reported. *Which*
runs count as duplicates is class 3 and belongs here. **Fix:** one sentence that points at
database.md, the one holder. Do not restate the rule.

## Smaller (not never-exempt)

- **Demo account in the good-row cycle.** Cycling 50 accounts gives 0000-1234-56 about 37 extra rows.
  Under the running ledger (John, 2026-12-05) the balance goes deeply negative, and Jordan gets about
  37 emails. After a drop in Azure this cannot be undone without a database reset. Exclude the demo
  account from the cycle, and have SampleFilesTest assert that it appears exactly once (if John
  approves the 128.47 row), otherwise not at all. That is one more line in a test already planned.
- **Amount.** State the exact pattern in the contract (`^\d{1,10}(\.\d{1,2})?$`, no whitespace) and
  "parsed as a decimal, never a float". Then "12.5" becomes 12.50 for the API's `Money`, and NIS-19
  has nothing left to guess.
- **One live drop per database.** Rehearsing in Azure uses up `PAY-20261204.csv`. The reset is
  NIS-19's or Platform's concern. Pass it to them as a note; it is not work for this card.

## Ceremony check

- The four planted guards in SampleFilesTest are cheap and right. Option (d) is fine from my seat,
  because the committed files are what the test checks and what the demo drops.
- `generate.mjs --check` runs in nothing (CI does not call it, and `.github/` belongs to Platform). Drop
  it: SampleFilesTest already catches the drift that matters, between the committed files and the
  seed. If the generator drifts from the files, nobody is harmed.
- No new checks, approvals or state are needed beyond the three prose fixes.

## Recommendation (ranked; about 20 lines of contract prose plus 1 test assertion)

1. F1 + F2 together: the precedence split by decider, plus the NIS-19 "first sent" wording and the
   two `detail` forms. Tell Services when it lands.
2. F3: the re-drop sentence points at database.md.
3. Exclude the demo account from the good-row cycle and assert it in the test. Drop `--check`.

**What would change my mind.** On F1: if NIS-19's plan already treats the order as "local checks, then
dedupe, then the CIS", the fix shrinks to the wording, but the wording is still needed, because the
contract is the holder. On F3: if database.md were not ratified, I would put the rule here instead.
