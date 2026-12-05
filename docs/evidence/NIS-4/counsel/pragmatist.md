# NIS-4 counsel: Pragmatist (plan mode, 2026-12-05, card at 05b3b80)

## Read

The scope is right and already lean. Each endpoint traces to a screen, the unused list endpoint has been dropped, and server stubs, paging and the "Not in this demo" features are deferred, each with its "if we do nothing" line. The card's title names customer, ops **and** internal endpoints, so the second file (`cis-internal.openapi.yaml`) is part of the ask, not creep. It is a small file (about 6 operations). Nothing in the plan builds another lane's work: CI stays NIS-3's, and the gateway and APIM routes stay NIS-21's and NIS-27's. The weak part is **the size band**, not the scope.

## Size: the band is low, and it hits a gated step

The plan says L, with about 650-850 yaml lines plus 120 lines of generator. That was written before the UI restatement. The 17 resolutions (D1-D17) each add schema, and D12a adds about 15 named examples. My count, which is a guess built from the shape and not measured:

- Public yaml: 17 operations, about 25 schemas (activity `oneOf` x3, request-create `oneOf` x3, timeline, rejection, payment run, quarantine row, the 7 shared error responses). That is about 550-700 lines of paths and schemas, plus about 350-500 lines of examples.
- Internal yaml: about 150-250 lines. Generator and its test: about 250-300 lines. Scripts: about 10.
- **Total: about 1,300-1,750 lines that `card-size` counts.** That is XL by the bands and **over the 1,000-line "before code" gate** in `.claude/CLAUDE.md`.

The plan defers the gate to "if the yaml heads past 1,000". Instead, **put it to John now, inside the counsel decision he already has to make.** Ask for a band of up to about 1,800 lines, with the re-plan trigger at about 2,200 or review round 3. Asking now is free. A stop at hour three of a Saturday card that blocks seven cards is not.

## Smallest version that is right (ranked trims, at most three)

1. **Trim D12a's example set, the main driver of growth.** Keep one default example per operation, using the design's data. Add the three request states for polling (SENT_TO_BILLING, CONFIRMED, REJECTED) and one 422 with two field errors. Write the 404, 409 and 429 bodies once as shared `components/examples` and reference them with `$ref`. Merge "a payment run in each status" into one list example that holds a run of each status, as the admin screen draws them. Drop the named empty-list examples: a test writes `HttpResponse.json([])` with the generated type in one line. Saves about 150-250 lines. *If we do nothing:* about 200 more yaml lines to keep consistent by hand, and more surface for review nitpicks.
2. **Fix the contract-tests deferral.** NOT DOING says "NIS-14/16 can add a contract test", but NIS-15 AC3 already holds "Contract tests against the OpenAPI spec" (Investigator #19). Point the line at NIS-15. This costs nothing. *If we do nothing:* the plan names the wrong holder, and the deferral looks unowned.
3. **AC #1 ("lint in CI") depends on NIS-3, which has no `.github/` and no plan yet** (Investigator #13). Do not build a workflow here: that is NIS-3's file. Wire `redocly lint` over **both** yaml files into `prebuild`, run it locally as evidence, and check AC #1 only once NIS-3's CI runs `npm run build`. Otherwise record it as a carried gap with John's word. *If we do nothing:* AC #1 is checked on a promise.

Correctly deferred, and I would keep them out: Java stubs, cursors, a `traceparent` response header in the spec (the OTel agent adds it; if we do nothing, the spec omits one header nobody codes against), and `duplicateOfPostedOn` (covered by `detail`).

## Calendar and review loops

This is a Saturday card on the critical path: four lanes wait on it. To keep it inside the day:

- Send the yaml to the UI lane for its check **before** writing the generator, as the plan already intends. Services (NIS-14/15/16/17) and Platform (NIS-21) need only the yaml.
- Brief the reviewer to look first at class 2 and at enum agreement: no account id on any customer path, query or body; `/internal/**` absent from the public file; `ops-admin` on every ops operation; enums the same as `database.md` and `events.md`. Example wording and ordering are DROP, not FIX NOW.

Re-plan trigger for the slope: if review passes round 2 on the generator alone, split the generator out to a UI-lane card and merge the ratified yaml.

The balance-rule question (NIS-6: $128.47 against $32.27) changes only one example value. Use the design's $128.47 and align it with John's NIS-6 answer. It does not block this card.

## Slope verdict

Healthy. The card deletes a prose-only contract and adds one source of truth with derived types and mocks. Its one second holder (the enums in `database.md` and `events.md`) is named and carded. The only drift is size, and that is fixed by honesty, not by cutting scope. None of my trims touches the never-exempt class.

## Recommendation

Go, with three changes: re-band to up to about 1,800 lines with John's word now; trim the example set as in trim 1; correct the two deferral lines (trims 2 and 3).

## What would change my mind

- **On the band:** a measured draft of the public yaml under about 900 lines with the examples in. Then L stands and the gate question is moot.
- **On the example trim:** if the UI lane shows the empty-list or per-status examples are needed for generated (not hand-written) fixtures that a test cannot build in one typed line.
