# NIS-13 counsel: Architect

Plan at 348efea. Read 2026-12-05 against wt/NIS-13 (HEAD 563d4c9), using the Investigator's corrections.

## Read

- **Seams: none crossed, none changed.** The page reads three operations from the ratified account API (openapi :548, :580, :612). It uses the generated types and the MSW mocks, and adds no new endpoint, field or enum. The plan matches the schema: `rowsQuarantined`, `statusReason` (`BAD_HEADER | null`), `amountRaw`, `detail` and `DeadLetterSummary.emails`. One correction: the plan's "on MSW until NIS-19 and NIS-17" should read **NIS-17 only** (Investigator claim 2). NIS-19 serves no read API.
- **Lane and home: correct.** Everything is under `apps/portal/`. Display copy goes in `display.ts`, which already says "every label lives here, once", and that follows account-api.md's "data, no display copy".
- **Azure (ADR-006): nothing local-only.** The page calls the relative `/api/ops/**` routes, with no host, port or path. MSW exists only in dev and test, as it already does. Eastern time is fixed in code (`DISPLAY_TIME_ZONE`), so the page renders the same on a UTC runner as in Azure. The parsing test reads `docs/contracts/payment-file.md` from outside `apps/portal`. That works: CI checks out the whole repo (ci.yml :40-58), gen-api already reads `../../../contracts`, and the portal has no Dockerfile whose context would cut it off.
- **Duplicated knowledge: the plan's holder count is wrong.** The Investigator corrected it (claim 9): the portal map is the **third** copy of the six texts. The first is payment-file.md, the second is `PaymentReason.java`, which writes `quarantined_row.reason_text`. Its `PaymentReasonContractTest` already checks the Java copy against the markdown. Separately, "Rejected · bad header" is a text with no declared ops-text home. The nearest source is payment-file.md "Run status": "`REJECTED`: bad header."

## Challenging the frame (three shapes tried)

1. **The API returns `reasonText`.** The DB already holds `reason_text` (NOT NULL), and NIS-17 is not built yet, so adding the field there is cheap. The portal map would go away. I rejected it. It changes a ratified contract, which is gated and its own card. It also breaks the deliberate rule "data, no display copy, the portal maps codes" (the schema's reasonCode description). By that rule, the DB's text column is the odd holder, not the portal's map.
2. **Machine-readable texts in the contract** (an `x-` map on `QuarantinedRow.reasonCode`), emitted by gen-api the way `REJECT_REASON_TEXT` comes from the rejected event's schema. This gives one home that both Java and the portal could generate from, and it is the shape I would choose with a free hand. I rejected it for now. It is also a gated change to a ratified contract, and it would mean reworking Java code that is already merged (NIS-19) on day 1 of 4.
3. **Generating from the markdown** (the plan's option B). I rejected it for the plan's own reason.

**The frame holds:** a checked copy, *if* the test ties all three holders together and not only two. Grade MINOR. The copies cannot drift silently. A text change touches three files, and the tests catch it.

## Smallest right version (about 200 lines, as planned; the test is about 10 lines more)

Ranked:

1. **Make the AC #2 test check three things, not two.** Parse the six codes and texts from payment-file.md with the same row pattern `PaymentReasonContractTest` uses. Assert that set-equals the enum in the generated `schemas.ts` (`QuarantinedRow.properties.reasonCode.enum`) and the map's keys, and that each text is exactly equal. Also assert exactly six rows, so a pattern that matches nothing cannot pass by default. Type the map `Record<QuarantinedRow['reasonCode'], string>` from the generated type, so a new code fails tsc. At runtime, an unknown code falls back to the raw code (NIS-7's rule, Investigator).
2. **Give "bad header" its home in a comment.** Keep the chip text in `display.ts` next to the map, with a comment that cites payment-file.md "Run status". Do not parse a prose bullet for one string.
3. **Record option 2 as a gap on the card** rather than build it. If we do nothing: three copies of six strings, all test-checked against payment-file.md. A wording change edits three files, but cannot ship half-done.

## Slope

Flat. The page adds one checked copy and removes the last use of PlaceholderPage (Investigator claim 12). It deletes nothing that is safety-bearing.

## What would change my mind

- If John wants the quarantine texts changed during the sprint (more than once), option 2 earns its contract card.
- If NIS-17's plan already proposes exposing `reason_text`, then settle it there with a contract card, before this map is built.
