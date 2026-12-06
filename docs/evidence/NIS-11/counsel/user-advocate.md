# NIS-11 counsel: User advocate (plan, 2026-12-05)

Seat: the customer, the ops clerk, and the demo audience. Material: the plan at 3d89b66, the Status artboard (local copy, text read), PRD §3, the rejected-event schema's four texts, the Investigator's report (its corrections taken as fact).

## Read

**Is this the next thing? Yes.** The page is the customer's half of the demo's live moment (a clerk confirms, the timeline moves; PRD §3 "Request status"). NIS-23 (Playwright move flow) and NIS-30 (Azure end to end) both wait on it. Right now, every wizard submit and every VIEW STATUS link lands on a placeholder. NIS-12 (ops console) is the other half of that moment, and the order NIS-11 then NIS-12 is sound.

**Will the demo hit a dead end?** I checked three risks and found none:
- **No 404 race after submit.** The Account Service inserts the row before it returns 202 (architecture.md:42), so the first GET finds it. The customer arrives already at "Waiting for confirmation", because the steps up to Sent to billing happen within milliseconds.
- **Side-by-side windows keep polling.** TanStack 5.108 counts a window as focused when `document.visibilityState !== 'hidden'` (focusManager.js:106). Two visible windows, customer and ops, both keep polling. Two tabs in one window catch up on refetch-on-focus. The audience sees the move either way.
- **The full 32-hex reference is right for the demo**, against the artboard's `corr-…` form. It is hex only, with no hyphens, so a double-click selects all of it for pasting into Jaeger. A copy button is not needed.

## What a customer or the audience would trip on (ranked)

1. **The rejected state has no artboard, and the plan leaves out the customer's next step.** Three of the four canned texts say "Please call us", and one says "Please choose another date." (`service-request.rejected.v1` schema).
   - The FOR SUPPORT reference with "Quote this reference if you call us:" is the answer to "call us". The plan should say outright that it shows on REJECTED and CONFIRMED, not only on open requests.
   - CHANGE OR CANCEL on a rejected or confirmed request makes no sense, and it is a button that does nothing when an interviewer points at it. Show it only while the request is open (`isOpen`). Size: one condition.
   - Optional: on REJECTED, a "Start a new request" link to the wizard. If we do nothing: the customer uses the nav, so put it in NOT DOING with that line.
2. **Name the artboard copy the plan leaves out** (Investigator #10): "· from the customer portal" after Submitted's time, "Not yet" as the pending Confirmed row's note, and "Quote this reference if you call us:" above the reference. "Keep the design's copy exactly" covers them in spirit, but NIS-23 finds things by text, so list them in the plan. Size: nothing in code; three strings.
3. **The reason text shows twice when rejected** (in the alert and in the row). An audience can read the same sentence twice as a rendering bug. Show it once: in the error Alert above the timeline (most visible), and have the row say "Rejected by billing system · <time>". AC3 still holds. Low cost either way. I rank it last, and I would not hold the card for it.

Not my seat, but noted from the user's view:
- **Different wording on two screens.** Overview's activity says "Confirmed by billing system" and the timeline says "Confirmed · email sent". Both are the design's words for different places, and neither confuses a customer. Whether `TIMELINE_STEP_TEXT` is a second holder is the Architect's question.
- **Retries are slow in production.** A real 404 shows its notice only after about 7 s of skeleton (Investigator #19). Nobody will hit it in the demo, and NIS-44 (portal query defaults) owns it. If we do nothing: a bad link waits 7 s before saying "couldn't find".

## Smallest version that is right

The plan as written, plus: hide CHANGE OR CANCEL when the request is final; FOR SUPPORT on every state; the three artboard strings named. Size: under 10 lines more. Still M, about 260-270.

## Slope

Flat. It replaces a placeholder with one screen. Every label and formatter it adds goes to display.ts, which already holds the others. It adds no feature the audience will not see.

## Recommendation

Proceed, with the changes above. Item 1 matters most: a rejected request is the one state the design never drew, and it is the state where a customer most needs to know what to do next.

## What would change my mind

- If John's demo script will never show a rejection, items 1 and 3 drop to a NOT DOING line.
- If the demo will read the reference aloud rather than paste it into Jaeger, then a short, grouped display form beats the full 32 hex.
