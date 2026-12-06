# NIS-12 counsel: Architect

Material: NIS-12 plan at 6ed533a, Investigator's report (treated as fact). 2026-12-05.

## Read

The plan stays in the UI lane (`apps/portal/` only; `contracts/` is read, never edited). It changes no
contract. It reads a second contract file instead of hand-copying the reason texts, and it takes the
delay limits from `schemas.ts`. That is the right shape.

**Seam.** The plan depends on the ratified `account-api.openapi.yaml` ops endpoints, used as written:
`limit` default 20, 404 and 409 AlreadyDecided on both decisions, 422 on reject and PUT, and a PUT
that replaces. NIS-17 is not built, but the contract is ratified, so building against the mocks is
allowed.

**Challenging the frame.** The real smell is in the seam, not the card. The yaml calls
`RejectDecision.reasonText` "Customer-facing" and makes it required, 1-500 characters. NIS-5 R2-F3 and
NIS-17 AC #6/#9 treat it as an ops-only note that never reaches the event: the customer text is decided
in Java (`ServiceRequestRejected.of(code)`). So the contract's own words and the agreed behaviour
disagree. I tried two better shapes:
- (a) The contract carries the code-to-text map itself, or drops `reasonText` from `RejectDecision`.
  That is the cleanest home, but it is a contract change, so it needs its own gated card.
- (b) The portal sends no customer text at all (option B). That relies on an agreement between lanes
  that is written down nowhere, as the plan says.

Option A holds under both readings of the field: whether the server stores it or ignores it, the text
is the right sentence. **So the frame holds for this card.** The drift should still go on the board as
a Later contract card. If we do nothing: the yaml keeps telling a future reader that clerks write
customer text.

## Gaps in the plan

1. **The preview can show the clerk the wrong sentence, and nothing would catch it.** Option A reads the
   schema's if/then pairs. Per the Investigator, `OneHomeTest` checks only that the `reasonText.enum`
   list matches Java's, in order, and only two of the four pairs are tested anywhere. If two pairs were
   swapped in the schema, the clerk would see one sentence and the customer would get Java's. gen-api
   should check what it can, for about 10 lines:
   - every if/then text is in `data.properties.reasonText.enum`;
   - the event's `reasonCode` enum equals the yaml's `RejectReasonCode` enum (a check across two seams
     that nobody makes today);
   - one pair per code.

   Checking the pairs against Java is a Services path (`contracts-java`). Leave Services a one-line
   courtesy note asking them to extend `OneHomeTest` to cover the pairs. Do not do it here.
2. **The plan names the wrong location.** The pairs are at `properties.data.allOf`; the top-level
   `allOf` is the envelope `$ref` (Investigator, claim 6). The generated `rejectReasons.ts` should emit
   only the code-to-text map, never the schema. Keep gen-api's "explicit path, public only" header
   true: name the second path in the header and in `HEADER`.
3. **Two facts would get a second home.**
   - The 3 s interval: `POLL_MS = 3000` already lives in `requests/queries.ts`. Import it, or move it to
     one shared place. Do not write a second `3000`.
   - The ops labels in `display.ts`: type them as `Record<RejectReasonCode, string>`, using the
     generated type, so a fifth code breaks the typecheck rather than showing a blank label.
4. **This is the first `useMutation` in the portal**, so it sets the pattern. Keep it small and in
   `ops/queries.ts`, and do not build a shared mutation helper yet. Settings: use the PUT's 200 body to
   set the cache (it is the stored state), not a guess at the result.

## Azure (ADR-006)

Nothing here assumes localhost or a fixed URL; the base URL comes from config, as today. One Azure
point: polling every 3 s through APIM Consumption (`rate-limit-by-key`, architecture l.89) is about 20
calls a minute per open tab, on top of the Status page's polling. Platform should set the limit with
that in mind. This is a note to Platform (the Operator's concern, not mine), not a change to this card.

## Lanes and concurrency

NIS-13 (ops payment-file runs, UI) shares the guard regex `/arrives with NIS-1[23]/` and `routes.tsx`.
NIS-38 (portal auth hardening, UI) has a finding at `gen-api.mjs:64`. Narrow the regex to NIS-13
only, and tell both card holders before landing.

## Smallest right version

The plan as written, plus gaps 1-4 above: about 25 more lines, about 425 in total, still in band L.

## Slope

Flat to slightly down. The card adds a generated reader and replaces the placeholder test key, and it
adds no hand-kept holder. Grade CLEAN, agreeing with the plan.

## Recommendation, ranked

1. Go with option A, plus the gen-api checks across the two contracts (gap 1), and file the Later card
   for the `reasonText` contract drift.
2. Reuse `POLL_MS`, and type the ops labels from the generated enum (gap 3).
3. Fix the plan's description of where the pairs are, and keep gen-api's "public files only" header
   true (gap 2).

## What would change my mind

- If NIS-17 turned out to put the clerk's `reasonText` into anything the customer sees: then option A
  becomes a guard that must hold, and the contract card becomes a blocker rather than a Later card.
- If John wanted the contract fixed now: then (a) replaces option A, and gen-api reads only the yaml.
