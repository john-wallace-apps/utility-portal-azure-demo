# NIS-10 counsel: Architect (2026-12-05, plan at d31fb93, code at 61531ae)

## My read

The seams are fine. The wizard calls only operations in the ratified public contract
(`docs/contracts/account-api.md`, "RATIFIED by NIS-4"). It never sends an account id. Its types and
mocks are generated. Every file it touches is under `apps/portal/`, which is the UI lane's. The NIS-4
restatement is the right key rule, and the card's description saying "once per wizard session" is out
of date (Investigator #8). Fix the description so nobody builds from it. Two things in the plan don't
match the contract, and the plan answers its one duplicated-knowledge issue with a comment instead of
removing it.

1. **The plan doesn't fully match the contract.** STOP requires `finalReading` (REMOTE or ON_SITE,
   yaml:1046). The plan's model, its validation and its NOT DOING list never mention it, so as
   written, STOP's `toBody` sends a body the server rejects with a 422. The design already shows the
   radio. START must always send `meterAccess` (yaml:1038), and the plan covers that through "phone
   required". The plan also doesn't say what happens on a 422 from `/addresses/check` (yaml:252).
   Show it inline as "couldn't check", the same way a field error shows.
2. **The field limits are written down twice, and the plan's fix is a comment.** Holders: the yaml
   decides, the Account Service guards, and `model.ts` would copy about nine facts (the minLength and
   maxLength values, the two patterns, phone 30, notes 300). The plan grades this MINOR, and I agree.
   But under `what-already-knows-this.md` §3, a MINOR gets fixed in the card or carded. It is never
   left as a recorded gap, and that is exactly how the plan's NOT DOING entry treats it.
   **Challenging the frame:** the plan treats generating the limits as a later job for a third
   holder. But `gen-api.mjs` already parses this same yaml on every dev, test and build run. It can
   write `components.schemas` out as a constant (`export const schemas = {...} as const`) in about
   10 generator lines and a 10-line test. Then `validate` reads
   `schemas.Address.properties.postalCode.pattern` and the second holder is gone. This is the house
   rule ("generated beats hand-copied"). It is in the UI lane, and it costs less than the comment
   plus the drift test that comment would eventually need. Only three rules stay hand-written,
   because the contract states them in prose, not schema: forwarding address required for MAIL,
   dates in the future, and START needing `meterAccess`. Each one gets a comment pointing at its
   yaml line.
3. **How the key compares "the same body" holds up.** `toBody` builds the object the same way every
   time, so `JSON.stringify(toBody(form))` is enough. No separate canonicalization step is needed.
   If the plan writes its own canonicalizer, that becomes another holder of a "sameness" rule the
   server owns (NIS-14 hasn't said how it compares bodies). I tried a simpler frame: make a new key
   on each entry to Review. It fails. Say body A timed out, the user clicks EDIT, changes nothing and
   comes back. A new key would create a second request. So comparing bodies is the better design.
   Keep the key and the last body in a `useRef` on `NewRequestPage`, never in a child component, so
   StrictMode's double render and unmounting a step can't reset them. The case where A's outcome is
   unknown and the user then edits it into B is a gap in the contract (there's no lookup endpoint).
   It isn't the portal's to fix. That's the Risk seat's call.

**Azure (ADR-006):** nothing here assumes localhost. `crypto.randomUUID` only works in a secure
context, and both localhost and the HTTPS Azure host qualify. Config is set at build time through
`VITE_API_BASE_URL`, which NIS-8 decided; this card doesn't reopen it. **Shared files:**
`test/renderApp.tsx` gets the `QueryClientProvider` and `ApiProvider`. NIS-9 and NIS-11 need the same
providers, so this card should land them once, generically (a fresh client per render), and tell those
lanes. Don't let three cards each add their own.

## Smallest right version

The plan as written, plus `finalReading`, a mapping for the address check's 422, and limits generated
in `gen-api.mjs` in place of the hand copy. That adds about 30 lines of code and removes a NOT DOING
entry. The size stays around 730, inside L.

## Slope

Flat to slightly positive. It removes a placeholder and puts the shared test providers in one place.
If the limits are generated, it adds no duplicated knowledge. As planned, it would add the first
hand-copied contract rule in the portal, and the next form (NIS-9 payments) would copy that pattern.

## Recommendation (ranked)

1. Add STOP's `finalReading` to the model, validation, fields and review, plus a test that checks
   STOP's body against the contract's required fields.
2. Generate the field limits from the yaml in `gen-api.mjs` and remove the "limits generated" entry
   from NOT DOING. This replaces the hand copy; it adds no new mechanism.
3. Keep the key in a page-level `useRef` and compare with `JSON.stringify(toBody(...))`, with no
   separate canonicalizer. Update the card description's key rule.

## What would change my mind

On (2): if the generated `schemas` constant brings the internal spec or anything else into the bundle
it shouldn't (it can't, since gen-api reads only the public file by explicit path), or if writing it
out costs more than about 40 lines in total. In either case, card it for NIS-9 to pick up instead of
leaving it as a recorded gap.
