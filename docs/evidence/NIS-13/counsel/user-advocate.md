# NIS-13 counsel: User advocate

Plan at 348efea. I read the plan, the Investigator's report, the design (Admin.dc.html, scratchpad copy), the PRD "Nightly payment file", payment-file.md, the openapi examples, OpsLayout.tsx and queryClient.ts. 2026-12-05.

## My read

**This is the next thing.** It is the top UI card. Its "if we do nothing" is right: an ops-only user lands on a placeholder, the PRD's "an ops screen shows the runs and the quarantined rows" has no screen, and NIS-30 (prove it on Azure) is blocked. The scope matches the design: four tiles, Recent files, Quarantined rows, two snackbar buttons. Choosing the contract's reason texts over the design's is right; that is AC #2.

**The plan's gap is the live demo moment.** NIS-30's story is "drop a file, see the run". The presenter drops the file, switches back to the browser and wants the new row. Two facts:
- **It already refreshes on focus.** `queryClient.ts:18` keeps TanStack's default `refetchOnWindowFocus`, with staleTime 0. The plan's "Try again and a remount refresh" undersells this: Try again only shows on an error. Write it down so no one turns focus refetch off, and so the presenter knows "switch back to the tab" works.
- **The first frame is likely to be a RUNNING run.** A run takes about 41 s, and the openapi has a named `running` example. The plan does not say what the tiles or the chip show for a RUNNING (or REJECTED) newest run. A blank, a "null" or a "NaN s" here is the most likely embarrassment on stage.

## Smallest version that is right (about +30 lines on the plan's 200)

1. **State the newest-run cases.** The tiles come from the newest run; a null count shows "—". RUNNING: chip "Processing", LAST RUN "Running · started 2:04 AM", no duration. REJECTED: chip "Rejected · bad header" (as the design draws it). The QUARANTINED tile's subline says "Need review below" only when the count is above 0, else "None to review". If no run has quarantined rows, the panel shows one empty sentence ("No rows need review."), not an empty table. Test the `running` example once, alongside the plan's empty and error tests.
2. **Fix the literal in the tile test: "2:06 AM", not "2:07 AM"** (Investigator claim 4: finishedAt 07:06:43Z truncates to 2:06). Do not change the contract's examples to match the design's minute. Note the deviation in the PR so the reviewer does not raise it under AC #1.
3. **Clerk details the plan leaves open:**
   - ROW as "1,503", per the design.
   - An unknown reason code shows the raw code, never a blank (NIS-7's inherited rule).
   - Null accountId or amountRaw shows "—".
   - Show amountRaw in the mono face the design uses for ACCOUNT. Then "12O.50" visibly has a letter O, which is the point of the quarantine. It also explains why valid rows read "54.10" rather than the design's "$54.10". Raw is correct (contract); put that in the PR as well.
   - Let the detail line wrap. Every cell is `white-space: nowrap`, and "Already posted 2026-12-03 in 00000000-0000-4000-8000-000000001203" would widen the table in the screenshot. It also repeats "already posted" after the reason text. That is acceptable for ops, so keep it, small and grey, as planned.

## Slope

Flat. The plan removes the last PlaceholderPage use and the guard test's dependence on placeholder text. The one added copy, the six texts, is checked by a test (and it is the third holder, after PaymentReason.java: Investigator claim 9, the Architect's seat). Nothing here goes unseen in the demo except the events dead-letter count, which the plan rightly leaves out.

## The carried live ops landing check

The plan says it will ask John whether to hold the card if NIS-14 (/me) has not merged. **I recommend not holding.** A hold blocks NIS-30, the Azure proof, which is the deadline's critical path. Moving the check to NIS-30 swaps Keycloak for Entra, which is a different sign-in. Better: merge NIS-13 and re-home the check on NIS-49 (portal follow-ups, UI, already behind NIS-13), adding a dependency on NIS-14. That keeps John's "2. yes" on a local UI card. John's call; offer it as option 1.

## Recommendation, ranked

1. Write the RUNNING, REJECTED and empty-quarantine displays into the plan, test the `running` example, and say focus refetch is the refresh.
2. Correct the test literal to 2:06 AM and list the two design deviations (minute, raw amount) in the PR.
3. On the landing check, offer John "merge, re-home to NIS-49 behind NIS-14" before "hold".

**What would change my mind:** if NIS-30's script reloads the page only after the run finishes, item 1 shrinks to the null em dashes. If John prefers to show "$54.10" as the design draws it, the raw-amount rule is the contract's and needs his word, not ours.
