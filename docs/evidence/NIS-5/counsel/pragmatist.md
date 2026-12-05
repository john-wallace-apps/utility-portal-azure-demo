# NIS-5 counsel: Pragmatist (2026-12-05, plan mode)

Material: the plan, Data's restatement and Services' answers on the card at d148f26, plus the Investigator's report. Where the Investigator corrected the plan, I treat the correction as fact.

## My read

The plan has the right scope for a contract card that blocks five others (NIS-14, 17, 18, 19, 22). Sunday's end-to-end run depends on all five, so the card has to land today. Two things put that at risk. The size band is low. And the internal lookup endpoint is a new seam that this card designs but that no other card builds.

## Where this card grows (the honest size)

- **Fixtures are the hidden bulk.** There are 5 schemas at about 50 lines each (about 250). If each of the 4 events gets 3-4 fixtures at about 25 lines, that is about 350 more. Add the records and constants (about 150) and the new yaml (about 80), and the code comes to roughly 800-850 lines, against the planned 450-650. That is still inside the re-plan trigger (about 1,300), so no gate is hit. But correct the band to **about 700-900**, or count the fixtures separately. (Estimate, mine.)
- **Cap the invalid fixtures at the rules that matter.** That means one per event for each of: a missing required field, an unknown extra field in `data` (the class-4 tripwire), a bad enum value, and, for payment.posted only, a float or negative amount. No combinatorial matrix. If we do nothing: the tests cover the same rules with 40% fewer files.
- **Maven wiring will take longer than planned.** Three pieces: test resources that live outside the module (`../../contracts/events`), a dependency (networknt) that is not in the Boot BOM, and a YAML reader for the enum check. Budget an hour for these. Keep the schemas as test resources only, because `contracts/` is outside the Docker build context (Investigator #10).

## Smallest right version: what I would change (ranked)

1. **Give the lookup endpoint builders before ratifying it.** Today it is designed here and built nowhere. NIS-14 has no internal endpoint, NIS-17 has no outbound call, NIS-21 has no `account-internal` audience or CIS client, and architecture.md has no CIS -> Account Service edge (Investigator, "Who builds the lookup"). Add one AC line to each of NIS-14 (serve the endpoint, 403 for a user token), NIS-17 (call it and check `accountId`) and NIS-21 (audience and client). Add one line to NIS-27 (never import the file into APIM). Update the architecture.md edge in this PR. The downstream cost is about 250 lines spread over three cards (guess), and it must be counted. If we do nothing: Sunday's move flow stops at the CIS with no details to show the clerk.
2. **Do the lint fixes the small way.** Add the new file path to the existing `lint:api` script line, and add `account.internal` to the `operation-required-role` enum in redocly.yaml (Investigator #7). Do not introduce an `apis:` key to fix a lint for one file. Drop the "Platform path, by agreement" step for `services/Dockerfile`: no lane owns it (Investigator #8), so add the one COPY line and say so in the PR.
3. **Put one shared UUID v5 helper in contracts-java for the deterministic ids** (about 20 lines, plus a test that a fixed input gives a fixed id). Without it, three producers each write their own helper, and one of them drifts. Class 3 depends on this id, so this is structure, not polish.

## Defer (each with what happens if we do nothing)

- **postedAt on a same-run DUPLICATE (NIS-4 change, gated).** Do not block NIS-5 on it. The schema only says "the CIS posting time". Take Services' fallback now and ask the gated question separately. If we do nothing: after a crash-resume, one payment carries an approximate timestamp, and the deterministic id keeps it single.
- **A dead-letter summary across the `.dlt` topics, and Service Bus retrying 5 times against Kafka's 3 (NIS-17, NIS-18).** If we do nothing: dead letters are counted per topic, which is enough for the demo.
- **Kafka headers vs the CloudEvents `traceparent` attribute (NIS-22).** Keep `traceparent` required in the envelope; it is cheap. If we do nothing: NIS-22 finds out whether the OTel agent needs headers too and adds them, a change that stays v1.
- **The ordering claim (wording only).** Fix the words in events.md: ordering holds per request on `service-requests`. No design change.
- **Event Hubs limits on 6 hubs (3 topics + 3 `.dlt`).** I recall a Standard namespace allows 10 event hubs, which would leave room, but that is a guess. The Operator or Platform checks it on Monday. If we do nothing and the limit is lower: DLTs share a hub or move to Service Bus.

## Never-exempt items: keep in full, do not trim

- **The class-4 schema guard stays, but as exact names with a short written allowlist.** The allowlist is `notifyEmail` (a boolean) and `fileName`, rather than pattern matching, which hits both (Investigator, "class-4 guard"). Prove it by deleting the guard and watching a test fail.
- **Keep `reasonText` (Risk's call on wording).** The customer needs to see the rejection reason, and dropping it would need a second lookup. Write it down as clerk-authored text addressed to the account's own customer, not customer data.
- **Keep `additionalProperties: false`** on every `data`.

## Slope verdict

One step that deserves a look, not a pattern. The card adds one synchronous edge (CIS -> Account Service) and one token audience. **Steelman:** it is the cheapest compliant route without reopening NIS-4 (a gated card). It also avoids a dual write, because the CIS fetches after the event arrives instead of the Account Service pushing over HTTP. Note one fact: the CIS still keeps the details in `work_item.payload` (Investigator #13, a ratified NIS-4 field), so the thin event removes only the copy in the events and the outbox. That is exactly what class 4 asks for. Fix the plan's wording ("live only in") so nobody later reads it as "the CIS holds no addresses".

## Day fit

It fits Saturday only if the work holds near 900 lines and the review closes by round 2. The thing most likely to make it slip is wiring the lookup endpoint's auth into NIS-21, not this card's code.

## Recommendation

Go, with changes 1-3. Correct the band to about 700-900 and keep the re-plan trigger at about 1,300. Do not wait for John's answer on postedAt.

## What would change my mind

- If NIS-21 cannot add a second audience and client cheaply (more than about 1 hour), I would weigh pushing the details over the existing `cis-internal` edge instead, as a gated NIS-4 change, against the lookup.
- If the fixtures pass about 500 lines, I would split the Java module into its own S card so the schemas can be ratified today.
