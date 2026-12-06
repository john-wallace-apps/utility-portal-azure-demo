# NIS-12 counsel: User advocate

Material: the NIS-12 plan at 6ed533a, the Investigator's report, PRD l.30 and l.46-47, yaml `WorkItem` and `RejectDecision`, the rejected-event schema. 2026-12-05.

## Read

**Is this the next thing?** Yes. Without this screen, the move flow stops at "waiting for confirmation" on screen. NIS-30 (prove it on Azure) is blocked on it. It is also the one place in the demo where the audience watches an ops person drive the event stream: the clerk clicks Confirm and the customer's timeline moves. Option A (the dialog shows "The customer will see: ...", read-only) suits the demo best. It shows John's "no free text from clerks" (NIS-5) on screen, not only in a contract. I back A. B would put a note no customer should read into a field the contract calls customer-facing. That confuses whoever reads it later.

The scope is right. It has the four data states, Eastern times, a fixed notice on a 409, and nothing nobody will see. The gaps I see are on the clerk's side of the screen:

1. **The clerk cannot decide without the address and the date.** Two of the four reason codes are "Address not serviceable" and "Date unavailable". The plan's "one-line summary of the details" must show, for each type, the service address (for a move, from and to) and the requested date. Otherwise Reject has nothing to judge against, and the walkthrough looks like clicking at random. The reject dialog should also repeat which request it is (type, account, address), so a clerk who looks away from a list that refreshes every 3 s cannot reject the wrong row. Cost: a few lines in the page and the dialog. It is sample data, display only, and nothing is logged (never-exempt #4 still holds).
2. **The auto-confirm controls need to show their state.** A switch that does nothing until a separate Save is a known trap. In a live demo, John flips it, forgets Save, and the queue just sits there. Pick one of two. (a) Save stays disabled until something changes, the form shows "Unsaved changes" while it differs from the stored value, and it shows "Saved" once the PUT returns (use the 200 body, so no refetch is needed). (b) The switch saves at once, sending it with the stored delay. (a) is the smaller change to the plan. While auto-confirm is on, the queue should also say so in one line, for example "Auto-confirm is on: requests confirm 10 s after they arrive." The empty state can say the same. Otherwise rows vanishing on their own look like a bug to the clerk and to the audience.
3. **Give feedback when a decision succeeds.** At the moment the row just disappears on the next refetch. Add a short snackbar such as "Confirmed: Move service, account 1001" (or "Rejected"). On a projector that is what tells the audience something happened. The app already has a snackbar pattern ("Not in this demo"). If there is no shared one, skip this and let the row leaving be the feedback.

**Small wording points (no new mechanism).** The request id is a long uuid in the first column: put it last or shorten it, since the clerk works by type, account and address. QueryPanel's fixed copy reads "We couldn't load your {what}". Pass a `what` that reads well for a clerk ("the work queue", not "your ..."). The ops reason labels belong in display.ts, as planned.

## Smallest right version

The plan as written, plus 1 and 2(a). Item 3 if a snackbar already exists. This adds roughly 40-60 lines on top of the plan's ~400. That stays inside the L band, and no re-plan is needed.

## Slope

Flat. It adds one screen, uses the existing QueryPanel and display.ts, and generates the text from the contract instead of keeping a second copy by hand. Nothing here is a patch on a concern that has no home.

## Recommendation

Approve with 1 and 2 as plan amendments (ranked: 1, then 2, then 3). The screenshot in the PR should show the reject dialog with "The customer will see:" filled in, and the auto-confirm line. Those two frames are the demo.

## What would change my mind

- If NIS-17 turns auto-confirm on by default and the demo script never shows a clerk deciding, 1 and 3 shrink to nice-to-haves. I am guessing that it does show a clerk: PRD l.30 lists the clerk as a user and l.47 calls auto-confirm "for unattended demos".
- If `details` for some type carries no address or date (I did not check `ServiceRequestDetails`), item 1 reduces to whatever fields it does carry.
