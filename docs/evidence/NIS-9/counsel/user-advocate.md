# NIS-9 (Overview and Billing screens): User advocate, plan mode

Material: the plan at 5d81bb4; the Investigator's report; code at 8673b94. Design-copy claims are not checkable by me (private canvas).

## Read

The right card, now. Overview is the first screen after sign-in and Billing is where the payment-file story ends (RECEIVED VIA). Both are placeholders today, and NIS-30 (Azure end to end) waits on this card. The plan is mostly the right shape for the customer: a state for each panel, Try again on error, out-of-scope controls go to the snackbar, design copy kept. Three things would show in the demo.

## Findings, ranked

1. **The payment-file climax would show two different amounts due (fix in the plan).** John said "1. yes" on NIS-7 (payment file contract): row 117 of PAY-20261204 pays Jordan's 128.47, so the live drop takes the balance to 0.00. Under the plan's option 2, Billing's CURRENT BILL is the newest statement, so it still says **$128.47, November statement, due Dec 18**, while Overview's AMOUNT DUE says **$0.00**. That happens on the very screen where the story ends, and an interviewer will notice. NIS-4 (account API contract) already recorded the answer, and Services accepted it: Billing's current bill takes amountDue and dueDate from the summary, and only the "November statement" label from the newest statement. LAST PAYMENT also comes from the summary. **Recommend:** follow NIS-4. Billing reads summary, statements and payments; the CURRENT BILL card waits on two queries. That is about 10 extra lines, and one failing read still greys out only its own panel.
2. **Paid-up and credit states need copy.** After the drop: does "$0.00" next to "Due Dec 18" and a PAY NOW button read as a bug? The contract does not say the server nulls dueDate at zero. **Recommend:** when amountDue <= 0.00, compare as a string or decimal (never a float), drop the due line and show "Nothing due". A negative balance shows "$x.xx credit", not "-$x.xx" as an amount due. That is 5-10 lines and one test. The open-request line should use `openRequestCount` for its number, not presence alone (Investigator #9).
3. **DETAILS on every request row: follow the design (open row only).** The extra link on closed rows sends the audience to SR-10311's status page, which nobody has rehearsed. NIS-37 (DB columns allow values the API forbids) records that SR-10311's seeded correlation_id breaks the API pattern, so that page could fail on the live stack. If we do nothing: a possible error page one click off the landing screen. The cost of following the design is zero.

## Smaller

- **The live sign-in check cannot finish on this card as planned.** It needs NIS-21 (Keycloak realm and gateway, PR #14 open) AND NIS-14 (Account Service /me, not started). Until NIS-14 lands, a real sign-in lands on the error page, and `ops` has never been driven in a browser. Recommend: do the Keycloak half here (jordan and ops get a token, the callback completes, sign-out returns to sign-in). Write the /me-dependent half (jordan lands on Overview, ops lands on the console) on a named later card, so the ops sign-in is not first tried in front of the interviewers. That is a question for John.
- **Timestamps:** the plan fixes America/New_York; NIS-4 said the browser's zone. On John's Eastern Mac both look the same. What matters to the viewer is that Overview's activity times equal NIS-11's (request status page) times, so `formatDateTime` must be the one holder and NIS-11 must import it. The promised note on NIS-11 is not there yet (Investigator).
- **Seeded vs mocked:** the screenshots on MSW show 4 activity rows and "1 open request". The live seed shows 3 rows and "No open requests" until the demo's move. That is the right story (the request appears after the move), but the PR should say so, so that nobody "fixes" the difference.

## Smallest right version

The plan as written plus findings 1-3: about 25 lines over the ~420 estimate, still band L.

**Slope:** fine. The plan adds holders (display.ts, QueryPanel) rather than patches.

**What would change my mind:** on finding 1, a John decision that Billing shows the statement amount rather than the balance, or the demo script never showing Billing after the drop. On finding 3, NIS-37 fixed and SR-10311's page driven on the live stack.
