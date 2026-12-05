# NIS-5 counsel: User advocate (2026-12-05, plan mode)

Read: the NIS-5 plan and notes at d148f26, the Investigator's report, PRD §2-§3 and line 94, handoff §4, draft events.md, NIS-17 and NIS-18 descriptions.

## My read

**This is the next thing.** It is in handoff §4's Saturday foundation, and it blocks the two demo beats the audience will actually watch: the clerk's queue (NIS-17) and the confirmation email (NIS-18). Nothing on the demo path is more pressing. John's "2. agreed" settles the shape: a thin event plus a lookup. For the demo audience this is a strength, not a cost. The claim-check pattern (keep customer data off the stream) is a governance story John can tell in one sentence. events.md should name it.

**Where the customer, the clerk or the demo could still break:**

1. **The move flow gains a link that no card owns.** The clerk's queue needs addresses (NIS-4 `WorkItem.details` is required; Investigator #13). After this card they arrive only through the new lookup. But NIS-14 does not build the endpoint, NIS-17 does not call it, and NIS-21/NIS-27 have no `account-internal` audience (Investigator, "Who builds the lookup" and "Identity"). If the call fails (a 403 from a missing audience is likely on Monday in Entra), every requested event retries 3 times and goes to `.dlt`. The customer's timeline then stalls at "sent to billing system" and the clerk's queue stays empty: a silent dead end in the middle of the walkthrough. **Fix:** this card adds AC lines to NIS-14 (serve the endpoint), NIS-17 (call it when the event is consumed, not when the screen renders, check `accountId`, and show stuck requests in the dead-letter summary) and NIS-21 (register the audience). It also says in events.md which state the customer sees when the lookup fails.
2. **Do not strip `reasonText` from `rejected.v1`.** The plan's class-4 ban on "free-text note[s]" in any event, read literally, removes the one line the customer reads on a rejection (draft: "customer-facing, shown on the Status timeline"). Narrow the ban to customer-entered text (meter-access notes, phone, addresses), and keep `reasonText` with a `maxLength`. The clerk picks a code with prefilled text (NIS-4 RejectDecision). Whether a clerk could type an address into it is the Risk seat's call, not mine.
3. **The email needs the request's facts, which the results events lack.** `notifyEmail` and `type` ride only on `requested`, but the Notification Worker consumes `confirmed` and `rejected`. Without them, a customer who unticked "email me" still gets one, and the email cannot say "your move is confirmed". **Fix:** copy `type` and `notifyEmail` (neither is PII) from the work item onto both results events. Adding them now costs two fields; after ratification it is a v1 additive change, still cheap, but NIS-18 would be built without them.

Smaller points: PRD line 94 promises the audience "keyed by account id (ordering per account)", but `service-requests` and `service-request-results` are keyed by request id. Either key them by account id or correct the PRD line, so John's answer to "how do you keep order?" matches the docs. Data's deterministic `payment.posted` id is the customer's guard against two "payment received" emails, and I back it. The plan text "details live only in `service_request.payload`" is wrong (the CIS keeps a copy in `work_item.payload`). That copy is fine for the story, since the legacy system of record holds addresses, but the sentence should be corrected.

## Smallest right version

The plan as written, plus: (1) AC lines on NIS-14, NIS-17 and NIS-21 for the lookup, and a stated failure state, about 10 lines of card text; (2) `reasonText` kept with the ban narrowed, about 0 code lines; (3) `type` and `notifyEmail` on the results events, about 10 schema/record lines and 2 fixtures. The L band still holds.

## Slope

Flat. Each change closes a demo dead end and adds no mechanism. Item 1 assigns work that the plan created and left without an owner.

## Recommendation (ranked)

1. Give the lookup an owner and a visible failure state (item 1). Without it, the headline flow can die silently on Azure day.
2. Keep `reasonText` (item 2).
3. Add `type` and `notifyEmail` to the results events (item 3).

## What would change my mind

- On item 1: a card I missed that already owns the endpoint, the call and the audience.
- On item 3: NIS-18 deciding to look the request up anyway (it already calls the CIS for the email address). Then the fields are redundant, and one lookup returning both is simpler.
