# NIS-6 counsel: User advocate (2026-12-05)

Material: NIS-6 (database schema, logins, grants, seed) plan v1 and `database.md` at 9c4820d, with the Investigator's corrections. John's words on the card: none yet.

**Read.** This is the next thing. It is a Saturday-morning contract (handoff §4), it sits at the top of the Data queue, and it blocks five cards. The schema itself is invisible to the demo. What the audience sees is the **seed**: the first screen shows its balance, the Billing table shows its rows, and the ops runs screen shows its history. Four seed choices decide whether the walkthrough holds together on the first click.

1. **Balance: the design wins. Use the ledger rule.** The contract's rule would put **$32.27** on the Overview where the design shows **$128.47**, a wrong amount due on the first screen (Investigator #1). The plan's ledger rule (all statements minus all posted payments = 128.47) is right, and it is how a customer reads a bill. But the old rule has a second home, **NIS-16 AC #4** (Investigator #2). That card must change in the same breath, or Services builds $32.27. John decides; I recommend the ledger rule.
2. **The $96.20 must not come back.** The seed posts the demo's $96.20 "from PAY-20261202.csv". payment-file.md calls that same sample file "clean, includes the demo account's $96.20". `payment_ops` is unseeded, so `file_name UNIQUE` cannot catch a re-drop. If anyone drops that file, the Billing screen either shows $96.20 twice or flags a "clean" file NEEDS_REVIEW. Either way it looks broken on stage. Fix: (a) state the seeded `payment_id`s on the card (events.md uses `BANK-20261202-000117`) so NIS-7 reuses them; (b) see 3.
3. **Seed the run history (reverse that NOT DOING), about 15 SQL lines.** The design's Admin screen shows earlier runs (1,977 rows, 1,611 rows, a rejected file). An empty runs screen with one live run shows a toy, not an operation. Seeding `payment_run` rows whose `file_name`s match the seeded payments' files does three jobs. It matches the design. It gives the seeded `cis.payment.run_id`s a run to point at. And a re-drop of PAY-20261202 becomes a clear "duplicate run" message instead of the trap in 2.
4. **Do NOT seed SR-10482 (the open move). Start the SR sequence so the live move gets that id.** The design's feed shows SR-10482 "Sent to billing", which is the state *after* the move the demo performs live. Seeded, it would be a second open move before the customer clicks anything, and the clerk's queue would hold a stale item. Seeding SR-10311 (completed start) alone is right. Starting the sequence at 10482 is optional polish: the live screen then matches the design exactly.

Smaller points, for the customer's eye:
- **Statement month.** NIS-4 says deriving it from the dates is ambiguous (the November period ends Nov 26). A statement shown under the wrong month confuses. Add `statement_month` (or one stated rule) beside the plan's `issued_on`.
- **Paid vs posted.** NIS-4's `postedOn` is the file date. Seed `posted_at` = Oct 2, Nov 3, Dec 2 (what Billing shows) and `paid_on` a day earlier, matching events.md's Dec 1.
- **`auto_confirm=false`** is the right demo default: the clerk confirms live, and that is the ops moment. But ADR-007 is the wrong citation (Investigator #7b). Cite the demo flow.
- Fake data: fine as planned (fake names, `@example.com`, `0000-9981-02` absent, `0000-2307-15` present).

**Smallest right version.** The plan as written, plus points 1 to 4: about 25 more SQL lines and one NIS-16 AC edit. The size band does not move.

**Slope.** CLEAN. One holder for the demo's figures. Adding 3 removes a NOT DOING; it adds no mechanism.

**Recommendation, ranked.** (1) Ledger balance, with NIS-16 AC #4 and `database.md` updated together: John's call. (2) State the seeded payment ids and seed the three historical runs. (3) Leave SR-10482 out of the seed and start the sequence at 10482.

**What would change my mind.** If John's demo script never shows the runs screen before the live drop, or he wants the Overview to open on the design's exact frame with SR-10482 already open, I would drop 3 or 4. The Billing screen is not saved (Investigator #4): if the canvas shows other Oct and Nov figures, the seed follows the canvas.
