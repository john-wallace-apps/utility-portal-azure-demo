# NIS-10 counsel: Pragmatist (2026-12-05)

Material: the NIS-10 (service request wizard) plan at `d31fb93`, plus the Investigator's report (taken as fact).

## Read

The plan is already near the smallest version that demos the move flow. It uses no form library, keeps no draft, and has one pure model and one submit hook. It builds nothing another lane owns. The status page stays NIS-11's (a placeholder until then), and the server stays the guard (NIS-14). The calendar fits: the card is labelled Sunday, planned on Saturday evening, and on the critical path to NIS-23 (the end-to-end Playwright video). The UI lane is the risk on the calendar. NIS-9, NIS-11, NIS-12 and NIS-13 all have to land before Monday's NIS-30 (the Azure end-to-end run, with the 6 PM decision). So NIS-10 should merge by Sunday midday, which leaves NIS-11 the afternoon before NIS-23.

**One gap must be added, not trimmed.** STOP's `finalReading` (REMOTE or ON_SITE) is required by the contract (yaml:1046) and shown in the design. Without it every STOP gets a 422. It adds about 20 lines.

## Smallest version that is right (about 650 to 800 code lines; the band is honest at L)

Keep the plan, with three changes:

1. **Drop "canonical JSON".** `toBody` builds the object itself, so its key order is fixed. `JSON.stringify(toBody(form))` compared with the last submitted string is enough, which avoids writing or importing a canonicaliser. The rule stays the same: one key per reviewed body.
2. **Put every other non-2xx in one error alert.** That covers 400, 403, 429, 5xx, network errors and a 422 from `/addresses/check`. 409 and 422 keep their own handling. Only RETRY reuses the key. *If we do nothing about `Retry-After`:* a user who retries too soon gets one more 429; in the demo, nobody gets there.
3. **Defer the select for several service addresses.** Show the first ACTIVE address read-only (the seed has exactly one, SA-0001). *If we do nothing:* an account with two ACTIVE addresses can stop or move only the first. It saves about 25 lines and one test. The server still checks who owns the address.

**Keep as planned (not polish):**
- the in-flight ref and the four guard-deletion proofs (a to d). These are the flagged path, and the Risk steward's class-3 concern applies;
- the 422 mapped onto fields. `validate` already keys its messages by pointer, so merging the server's errors costs about 10 lines;
- the 409 reset;
- the `renderApp` providers. NIS-9 and NIS-11 need them too, and NIS-10 is first, so NIS-10 owns that change. Say so on those cards.

**Address-check timing.** The plan's "query enabled when the four fields are valid" is simpler than NIS-4's "on blur, and again on Continue", and the server checks again at submit anyway. Keep the plan's version and record the difference on the card in one line, so nobody re-litigates it in review.

**Unknown outcome, then an edit** (body A times out, then body B goes with a new key, so both may exist). Defer it. *If we do nothing:* in a rare timeout-then-edit case there are two requests. That is visible and the clerk can cancel one. It is not a payment, so it is outside the never-exempt class. Fixing it needs a lookup endpoint that the contract does not have.

## Where the size will grow

Most of the growth will be in design-faithful markup and CSS for five screens, and in the review step rendering three shapes. Expect the page and step components to come in near 550, not 450. Tests will add 500 to 700 lines beside the band. The plan's re-plan trigger is 1,000 lines, tighter than the gated step (about 2x the band). Keep the plan's 1,000 as the point to stop and look, and remember that John's gate sits higher.

## Slope verdict

Flat. The card adds one second holder of the field limits, and the plan names it and gives it a way out (generating the limits in `gen-api.mjs` if a third holder appears). There is no unhoused concern, and nothing is built for later.

## Recommendation

Approve, with `finalReading` added and changes 1 to 3 above. Aim to merge by Sunday midday. Review stops at round 3, and round 3 must not fix the fix of round 2's fix.

## What would change my mind

- If the Architect shows that `JSON.stringify` order is not stable through `toBody` (a spread from form state, for example), keep the canonical comparison.
- If the User advocate says the demo account will hold two ACTIVE addresses, keep the select.
- If NIS-14's plan compares bodies in a way that a client string comparison would disagree with, that is a contract question for Services. It is not a reason to grow this card.
