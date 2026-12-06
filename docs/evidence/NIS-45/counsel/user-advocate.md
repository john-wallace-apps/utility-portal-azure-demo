# NIS-45 counsel: User advocate (rules mode)

Material: card NIS-45 (plan, 2026-12-05 21:29 ET), commit cc7ad31 (lanes.md: 2 rows changed; journal: 3 lines appended), the Investigator's report, HANDOFF-2026-12-05-platform-6a.md. Read 2026-12-05 21:31 ET.

## Read

- **Customer, ops clerk, demo audience: no one sees this.** It is an ownership line in a process table. Nothing about a screen, a word or a state changes, and no brand or data question arises. That is fine for a rules card. It also means its whole value is in keeping the lanes from colliding on the way to the demo, and its whole cost is calendar time.
- **Is it the next thing?** John's word decides, and it is on record: his "yes" to "a fresh agent would take NIS-45 ... and then NIS-46" (handoff 6a, lines 6-8 and 22). By ordinal it is at the bottom of the Platform queue, below NIS-22 (observability), NIS-24 (tunnel fallback) and NIS-25 (Azure Bicep/azd). NIS-25 is on the demo's critical path (handoff §4: Monday is Azure, with a 6 PM decision point). His word outranks the ordinal, so I do not argue the order. I do argue the pace: the edit is 2 prose lines, so the card should spend minutes, not an evening, before Platform reaches NIS-25.
- **The scope addition (db-schema-tests in the Data row)** is right for the people who use the table. Data built it (NIS-6, PR #8) and it tests what the Data row already owns (migrations, seed). It names Data's path without changing who works on it, so it settles a fact rather than moving work. The plan already says Data is told with the other holders, and that covers it. If we did nothing: a third module stays unowned, and the next lane to trip on it pays the same small card again.
- **Labels in parentheses** ("shared JWT validation", "shared test fixtures") help a fresh agent reading the row cold. Keep them.
- **The extra unowned paths the Investigator found** (`services/mvnw`, `.mvn/`, `.dockerignore`; `docs/contracts/`, `docs/adrs/`, `setup/`, `backlog/`) are not demo-visible, and no open card is fighting over them. Leaving them out is correct. If we do nothing: a lane may edit `mvnw` without asking. That is harmless before Wednesday.

## Smallest right version

The commit as it stands (about 2 lines). Do not widen it.

## Slope

Flat. One table, one home, no new mechanism. It removes a gap and adds no rule.

## Recommendation

1. **Land cc7ad31 as is.** Merge, refresh the root, and send one short message to the live holders (Services, Data, UI) naming lanes.md and the two changed rows.
2. **Hold the ceremony to the card's size.** The synthesis is the one second reader (shared senior-counsel §4). Skip extra review rounds, then go to NIS-46 (John's word) and then NIS-25, which is what the demo waits on.

## What would change my mind

- A live Services or Data holder objecting to the db-schema-tests line. Then drop that line and card it separately, rather than holding the two promised lines.
- Evidence that Platform is behind on NIS-25 for Monday. Then I would ask John whether NIS-46 still goes before NIS-25. NIS-45 itself is too small to be worth reordering.
