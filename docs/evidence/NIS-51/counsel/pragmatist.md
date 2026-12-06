# NIS-51 (split a Deploy lane off Platform) — Pragmatist, rules mode

2026-12-05 21:49 ET, against 8c7b7e4 in wt/NIS-51. Investigator's corrections taken as fact (13 files, +33/-28; the 7th non-card file is the journal; the stale lane mentions it lists).

## Read

This is already the smallest version that does the job. The Coordinator asked for four things; the plan adds two more (nis-pickup's lane list, ready.sh usage) because without the first, `/nis-pickup Deploy` refuses. That is not gold-plating. The cost is about 15 lines of prose/config plus 12 frontmatter lines across 6 cards. It fits Saturday night, and it pays off on Sunday: `ready.sh Deploy` already prints NIS-25 (Bicep and azd, Investigator #3), so a Deploy session can start the Azure chain a day before the Monday 6 PM decision point, instead of queueing behind NIS-24/22/31/32/46. Doing nothing costs the most here, which is why the card exists.

Size band: honest. It did not grow in the build. The "seventh file" re-plan trigger fired on paper only: the journal is required by the Definition of Done, so it is not scope. Do not re-plan for it.

## Where it could grow, and what to hold off

The Investigator found stale lane mentions elsewhere. Only one is worth touching in this PR:

1. **Fix in this PR (2 lines):** `docs/architecture/architecture.md:178` "infra/ … (Platform lane)" becomes Deploy, and `:26` Gateway "Platform" becomes "Platform (nginx) / Deploy (APIM)". This is a read-first doc, and a fresh Deploy agent reads it before lanes.md. *If we do nothing: a Deploy agent reads that infra/ is Platform's and asks Platform before touching it. lanes.md wins, but it costs a round trip on Monday.*
2. **Defer:** dev-practices.json puts review cards in `-s Platform`. That file is synced by dp-sync, so the change is not ours to make here. *If we do nothing: Deploy's review cards sit in the Platform column; the assignee still says who owns them.*
3. **Defer:** NIS-17 (Mock CIS dead-letter count) has the note "ask Platform" about infra/. *If we do nothing: Services asks Platform, and Platform points to Deploy. One message.*
4. **Defer, no rule change:** NIS-28 (deploy pipeline) has to edit codeql.yml and the ruleset, which Platform owns. lanes.md's existing "with that lane's agreement on the card" covers this. Do not give `.github/rulesets/` to Deploy. *If we do nothing: one agreement line on NIS-28 when it is built.*
5. **Out of scope:** CLAUDE.md:117 "Playwright … in the Platform lane". That card (NIS-23) moved to UI before this card, so it is not NIS-51's to fix. *If we do nothing: one stale clause; the board is right.*
6. **"While I was here":** the NIS-45 follow-up line in the journal. It is one line in a shared, append-only file, so leave it. Pulling it out would cost more than keeping it.

NOT DOING (no Deploy port block, no Deploy handoff doc) is right. Deploy runs no local stack, and the cards carry the seams.

## Slope

Flat. One lane row, and one status added to every list that names the lanes. No new mechanism, and nothing to encapsulate: these lists are independent roles (config, validation, docs). Not another patch on a concern that has no home.

## Recommendation

Ship it with item 1 (2 lines). Merge main first: the branch is 2 commits behind, both on the NIS-51 card itself, and they do not conflict. Then do one review round. Do not open a round for items 2-6; if the reviewer raises them, record them as gaps with the lines above. Nothing here touches the never-exempt class: this card routes the cards that handle OIDC and secrets, and it does not build them.

## What would change my mind

- If a Deploy session cannot be staffed before Monday, the split gains nothing until then. It is still cheap, so ship it anyway.
- If another lane commits to one of the six moved cards before this merges, take their text and re-apply the two frontmatter fields, as the plan says. If that happens more than once, move the cards by board commits after merge instead.
