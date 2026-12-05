# NIS-15 counsel: User advocate

NIS-15 is the Account Service's billing reads and address check, served through the Mock CIS. Plan read at 7f3126e. Investigator's corrections taken as fact.

## My read

**It is the next thing.** John said "1. yes" to the fresh agent taking it. It is the backend for three of the five customer screens. NIS-9 (Overview and Billing) is In Progress against MSW, and NIS-10 (the wizard) already calls `/account/service-addresses` and `/addresses/check`. Sunday night's end-to-end run cannot happen without it. Nothing on the demo path outranks it in the Services lane.

**What the audience sees, checked against the PRD and the screens:**
- Billing, "payment history showing which bank file each payment arrived in": the payments passthrough carries `fileName` (account-api.yaml line 189). Covered.
- Overview's open-request card: the plan reads it live from `account.service_request`. The account seed has only one CONFIRMED request (SR-10311), so the demo starts at 0 open requests and moves to 1 after the move is submitted. That change is the demo's story, so option (c), reading it now, is right. Returning 0 until NIS-14 lands would break the beat. The open set {SUBMITTED, CHECKED, SENT_TO_BILLING} matches the PRD timeline: "waiting for confirmation" is SENT_TO_BILLING, and a confirmed or rejected request drops off.
- Demo identity: the realm's `jordan` carries `0000-1234-56` (NIS-21 branch), which is in both the CIS seed and the account seed. The first live sign-in will not hit the "CIS 404 → 403" path. All names are Demo Utility Co. and sample data.
- Error states: NIS-9 renders every panel error as fixed copy plus Try again (its plan, item 6). NIS-10's address check shows "We couldn't check this address" with Retry. A 503 or a 403 from this card lands on screens that already handle it, with no stack trace. The 503-then-200 retry the plan tests is the one a customer would actually do.

**What is wrong or would mislead a reviewer (text fixes, no code):**
1. "The way out" says a 403 lands on the not-authorised page. It does not (Investigator #19). It lands on NIS-9's panel error with Try again, and Try again cannot fix a missing account. That is acceptable for a case the demo never reaches. Reword it to say what really happens, and do not build anything for it.
2. AC #4 (identical 422 for an unknown or foreign `serviceAddressId`) has no HTTP endpoint in this card (Investigator #25). Reword the AC as "the ownership lookup gives an identical empty result for both; the HTTP 422 is proven in NIS-14", so the reviewer does not fail a criterion the card cannot meet.
3. The card header still says "Counsel: no (S card)". The seed-switch hand-off names NIS-14, but NIS-14 does not carry it (Investigator #22). That costs the demo its activity feed (seeded payments and SR-10311) if nobody picks it up. Put a note on NIS-14 now, not "when this lands".

**The live drive.** "Driven with real Keycloak tokens against the real Mock CIS" is the only part of Done that proves the chain the audience will see. Keep it. It does not need to wait for NIS-21 to merge: use the realm file from the NIS-21 branch and bring up the containers with the `all` profile (Investigator #17). If even that is blocked at build end, record it as a gap ("if we do nothing: the first real Overview load is Sunday night's end-to-end run") rather than holding the merge.

## Smallest right version

The plan as written, at about 350 code lines, plus the three text fixes above (a few lines on the card and one note on NIS-14). I would add nothing for the customer or the clerk. The ops clerk does not touch these endpoints.

## Slope

Flat. Passthrough and forwarding keep this service from growing a second copy of the billing or address rules, which is also why customer-facing wording stays in one place: the CIS's 422 messages appear unchanged in the wizard.

## Recommendation (ranked)

1. Fix "the way out" and the AC #4 wording, and update the stale header (text only).
2. Put the seed-switch note on NIS-14 now, so the Overview activity feed is not empty on demo day.
3. Optional, no build cost: offer NIS-31 (demo script) a resilience beat. Stop mock-cis, the Overview shows "Try again", start it, and Try again works. The test already proves it.

## What would change my mind

If NIS-9's Overview showed the problem's `title` instead of fixed copy, the 503 text would reach the audience. I would then ask for wording that fits every screen it can appear on, for example "Your account details are unavailable right now. Try again shortly.", because the current "Billing is unavailable" reads oddly in the wizard. As NIS-9 is planned, the wording never shows.
