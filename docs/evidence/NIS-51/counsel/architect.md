# NIS-51 (split a Deploy lane off Platform) — Architect, rules mode

2026-12-05, commit 8c7b7e4 against origin/main dfeb489. Uses the Investigator's corrections (claim 8 STALE: lane names live in more than the plan's six places).

## Read

The shape is right. lanes.md stays the one home for path ownership, and the other holders are short lists in different roles (statuses, rule summary, the validator in nis-pickup, usage text). No contract under `docs/contracts/` changes and no ADR is departed from. Nothing here assumes localhost (ADR-006); it gives the Azure half a session of its own.

**Challenge the frame.** I tried three other shapes. (a) A second Platform session: breaks "one agent session per lane", and the roster is keyed by lane. (b) Ownership by card instead of by lane: a bigger rule change on day one of four. (c) Deploy also takes `.github/`: CI and CodeQL prove the local build, so they belong with Platform. **The frame holds.** But the split turns two edges that sat inside one lane into cross-lane edges, and the change does not name them:

1. **Gateway and identity are now halves in two lanes.** nginx and the Keycloak realm (Platform, `local/`) against APIM and Entra (Deploy, NIS-34 and NIS-26). The facts they must agree on already have homes: routes in `contracts/account-api.openapi.yaml` (NIS-34 imports it, so it is generated, not copied); roles `customer`/`ops-admin` and the account claim in `docs/contracts/account-api.md`. So no new contract is needed. One decision is still open across the line: NIS-26's 13:45 note (Keycloak client secret vs managed identity, "decide with Services (NIS-15)"). It now has a Platform half and a Deploy half.
2. **NIS-28 must edit Platform paths**: `codeql.yml` (`actions` language) and `.github/rulesets/main-merge-gate.json`. Under lanes.md that needs "a seam card or that lane's agreement on the card". Nothing on NIS-28 says so.
3. **Stale second holders.** `architecture.md:178` tags `infra/` "(Platform lane)". `architecture.md:26` gives the whole Gateway (APIM included) to Platform. NIS-17's note says "infra/dev-servicebus.bicep … ask Platform". Line 165's "lanes.md wins" covers the tree tags but not the component table. Each is a wrong pointer that a fresh Deploy or Services agent would follow.

## Smallest right version (about 6 more lines)

Ranked:
1. **architecture.md, 2 lines, in this PR**: `infra/` tag becomes Deploy; Gateway row lane becomes "Platform (nginx), Deploy (APIM)". CLAUDE.md requires this: "When … the architecture changes, the card updates the doc in the same PR." It makes an eighth file and passes the plan's "seventh file" trigger again (the journal already passed it once). Amend the plan line rather than re-plan: no design decision changes.
2. **NIS-28, one note line, in this PR** (the card is already in the diff): "codeql.yml and main-merge-gate.json are Platform's: agree on this card, or hand Platform a line; ruleset re-apply is John's (gated)." **NIS-17's** "ask Platform" becomes "ask Deploy": this is a Services card, so pass it to the Services holder in the "live lane holders told" step. Do not edit another lane's card in this PR.
3. **lanes.md: name the deploy workflow's file** (for example `.github/workflows/deploy.yml`) instead of "the deploy workflow (NIS-28)". Ownership should be decidable by path, and two lanes now split `.github/`. If the name is not known yet, NIS-28 writes it into lanes.md when it adds the file.

Not mine, noted: `dev-practices.json` review cards default to `-s Platform -a platform`. That file is synced, so do not edit it here. If we do nothing: Deploy's review cards land in Platform's column and the author re-tags them.

## Slope

Flat. This deletes the "until Monday" line and adds one row; no mechanism is added. Item 1 removes a duplicate and adds no rule.

## Recommendation

Approve with items 1 and 2 in this PR. Item 3 can ride NIS-28.

## What would change my mind

- If John wants architecture.md left as the design-time record (frozen), item 1 becomes "delete the lane tags from the tree, leaving lanes.md the only holder". That is better still, but a larger edit.
- If Platform and Deploy will run in the same session most of the time anyway, items 2 and 3 are ceremony.
