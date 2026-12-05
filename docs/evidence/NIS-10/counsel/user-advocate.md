# NIS-10 counsel: User advocate (2026-12-05)

Seat: the customer, the ops clerk, the demo audience. Material: the plan at `d31fb93`, the five design
screens, `docs/product/prd.md`, and the Investigator's report (whose corrections I take as fact).

## My read

**It is the next thing.** John said "yes" (2026-12-05) to taking it ahead of NIS-9 (the bills screen).
The move flow is the demo's spine: PRD:103 (Sunday, end to end locally) and NIS-23 (the Playwright
video) both wait on it. The ops clerk does not see this card. The plan's shape is right for the
customer: three steps, one review screen whatever the type, inline address check, a way out of every
disabled state, and 409, 422 and 5xx each leading somewhere. The seed matches the design's demo
path: SA-0001 (42 Elm Street, 43215) moving to 118 Lakeview Drive, 43054, which is serviceable.

## Where a customer or the audience would trip

1. **STOP has no final-reading choice** (Investigator: required at yaml:1046 and shown on
   RequestStop). As planned, every STOP fails at submit with a 422 on a field the screen never
   offered. That is a dead end. If an interviewer asks to see Stop, the demo shows an error it cannot
   fix. Add the REMOTE / ON_SITE radio to `StopFields`, `validate` and the review. About 20 lines.
2. **The address check has no visible states for "checking" or "the check failed."** The plan disables
   CONTINUE while the check is pending or false. It does not say what the customer sees while waiting,
   or when `/addresses/check` returns a 422, a 5xx or a network error. In those cases CONTINUE stays
   disabled with no reason given, which breaks the plan's own "way out" rule. Fix: show
   "Checking address…" while pending, and on an error show "We couldn't check this address right
   now" with a retry. About 15 lines. The server rechecks at submit anyway, so this is for the user,
   not a guard.
3. **Responses the plan does not map** (429, 403, or anything else) need one catch-all branch: the
   same error alert with RETRY, never a blank screen or raw problem JSON. The 5xx or timeout wording
   should tell the customer not to edit, because an edit makes a new key and possibly a second
   request (Investigator, "unknown outcome"). For example: "We couldn't confirm your request went
   through. RETRY sends the same request safely." This is copy only, and it puts the plan's own
   key rule in words a customer can act on.

## Design items the plan does not name (cheap, visible on screen)

- The **step-1 banner** ("Opening a brand-new account isn't available online in this demo…"). The PRD
  makes this banner the answer for leaving out onboarding (prd.md:66). Without it, a demo viewer
  asks "can a new customer sign up?" and nothing on screen answers.
- The **step indicator** (1 Request type, 2 Details, 3 Review & submit). The read-only
  **"Service: Gas"** and **"billed to your existing account 0000-1234-56"** lines on Start.
- The **"Email me at <email>"** checkbox. The design shows it on Move, and the review's "Updates"
  row appears for every type. Offer it on all three types so the review never shows a setting the
  customer could not change.
- For NIS-23: use labels and button names that match the design copy exactly (CONTINUE TO REVIEW,
  SUBMIT REQUEST, the field labels). Then the video's test can find elements by role and label
  without test ids.

Not worth changing: the select for several service addresses will never appear in the demo (the seed
has one address), but it is about 10 lines and stops a real customer from stopping the wrong address.
Keep it. The 409 reset to step 1 loses what the customer typed, but per the plan a 409 now means only
a bug or a second tab. Acceptable.

## Smallest right version

The plan as written, plus items 1 to 3 and the design items above: roughly +80 lines over the ~700
estimate, still in band L. No new mechanism and nothing removed.

## Slope

Flat. The plan replaces a placeholder with the screens the design already drew. The only new concept
is one that has to exist (the key per reviewed body). None of my additions is a feature; each fills a
missing state or a field the design already shows.

## Recommendation (ranked)

1. Add STOP's final-reading radio before building (a dead end otherwise).
2. Give the address check visible pending and error states with a way out.
3. Add one catch-all error branch, with "don't edit, RETRY" wording on unknown outcomes.
The design items ride along with these as part of the same work.

## What would change my mind

If John says the demo will only ever show Move, item 1 drops to a NOT DOING line. It would need an "if
we do nothing" saying Stop errors at submit, and I would still rather spend the 20 lines. If the
Pragmatist shows the band is at risk, the design items (stepper, Gas line) go first. The banner and
the three ranked items stay.
