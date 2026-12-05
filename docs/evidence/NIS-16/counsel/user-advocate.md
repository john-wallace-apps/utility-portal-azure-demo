# NIS-16 counsel: User advocate

Seat: the customer (balance, bills, payments, the address step in Start/Move), the ops clerk (the payment-file runs and quarantine screen), and the demo audience. Material: the plan at 91c342a, plus the Investigator's report (its corrections are taken as fact).

## My read

**It is the next thing.** Nothing a customer or clerk sees can show real data until this card lands. NIS-15 (billing reads), NIS-17 (work queue) and NIS-19 (payment processor) all call it, and Sunday night's milestone ("a payment file from drop to posted", PRD) cannot happen without it. John said "1. yes" once NIS-6 merged. Nothing else on the Services path is more pressing.

**The plan is pointed at the numbers the audience will see**: 128.47 due, the three Oct/Nov/Dec payments newest first, the NY business-day `postedOn`, and DUPLICATE carrying the original posting. The demo's best line is "send the same file twice and nothing posts twice". AC #1 and the driven resend give John that line directly.

**Three gaps would reach a screen.** None is in the never-exempt class. Each is a line in the plan, not new scope:

1. **The address check must return `services`, not only `serviceable`.** `AddressCheckResult` requires `services: [Commodity]` (Investigator, "what the material leaves out"), and the plan names only the serviceable rule. That response feeds the customer's Start/Move address step. A missing required field breaks the UI against the contract, or leaves the wizard with no "Gas available" to show. Read `serviceable_area.services`. Return an empty list when the address is not serviceable, never null. Size: a few lines.
2. **The DUPLICATE outcome is the clerk's headline row, so its read must not fail.** The design's ops screen shows `PAY-20261204.csv` with one DUPLICATE_PAYMENT_ID row, whose text is "already posted on {date}" (payment-file.md). The plan reads the original's runId/postedOn after the `DuplicateKeyException`. If that read runs inside the aborted row transaction, Postgres refuses it. The demo's showcase row then becomes a 5xx, and the whole run fails on screen (Investigator fact). Say in the plan that the read runs after the row's rollback. AC #1's second call (DUPLICATE for every row) will catch it if it does not, so this is a plan line, not a new test.
3. **Say that `file_name` comes from the batch's `fileName`.** The PRD's Billing screen promises "payment history showing which bank file each payment arrived in". `cis.payment.file_name` is NOT NULL, so it cannot be silently skipped, but the plan's batch step never names it. One word in step 2.

**Can wait, with the reason:**
- *ACCOUNT_NOT_FOUND versus DUPLICATE precedence* (the Investigator's open point). The seed keeps the demo's not-found account (0000-9981-02, absent) apart from the duplicate target (BANK-20261203-000877 on 0000-4410-77). The demo cannot hit the case, and either answer leaves the ledger untouched. Write the chosen order in a code comment and tell NIS-19. If we do nothing: one undocumented rule that NIS-19's quarantine reason depends on.
- *No-address account → 500*: unreachable with the seed. Fine as NOT DOING, provided the 500 is a problem+json with no stack trace. John may curl these endpoints live in the walkthrough. Boot's error attributes must not include the trace or the message.

**Embarrassment check.** The seed is "Demo Utility Co." sample data: Jordan Rivera, Sample Customer NNN, @example.com addresses (R__seed.sql header). There are no screens in this card, and the class-4 log test keeps contact and address payloads off the console John might show. Nothing here imitates a real utility.

## Smallest version that is right

The plan as written, plus the three lines above (services list, read after rollback, fileName). That is about 10 code lines over the ~600 estimate. I would not split reads from the batch: both are on Sunday's path, and a split adds a second review for no demo gain.

## Slope verdict

Flat for my seat. Everything the plan adds is something a downstream screen or the payment run needs. The one piece no audience sees is `service-security`, and that is the Architect's and Pragmatist's call, not mine. It is invisible to users either way.

## Recommendation

Approve with the three plan lines added. For the drive evidence, record a resend that shows DUPLICATE with the original runId and NY postedOn, and one address check that shows `services: ["GAS"]` for 43215. Those two outputs are what the clerk and the customer will see second-hand on Tuesday.

## What would change my mind

- If the design's Start/Move screen does not use `services`, gap 1 drops to contract conformance only. It still has to be in the response, but not as a demo point.
- If NIS-19 slips past Sunday regardless, the batch is still needed this card, because the batch is the class-3 core. In that case I would push the driven resend evidence harder, since it becomes the only proof of "posts once" before Monday.
