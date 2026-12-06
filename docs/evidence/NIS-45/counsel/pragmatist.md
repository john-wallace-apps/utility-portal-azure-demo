# NIS-45 counsel: Pragmatist (rules mode)

Material: card NIS-45 plan, commit cc7ad31 against origin/main, Investigator's report. Written 2026-12-05.

## Read

Right-sized. The card asks for two paths in the Services row. The diff is 2 changed table lines in
lanes.md plus a 3-line journal entry (Investigator #9). Nothing smaller would do the job. lanes.md is
the only file that says who owns a path (#8), so this is no second copy. It fits Saturday evening, and
it does not delay NIS-46 (card-review.md, a different file).

## Scope calls

- **`services/db-schema-tests/` added to the Data row: keep.** It goes beyond what the card asked
  for, but it is the same gap (a module merged without an owner), in the same file, in one line, and
  it is named in the plan and in NOT DOING. Data built it in NIS-6 (#4), so this records a fact and
  does not move ownership. Doing it later would cost a whole second card for one line. Condition: Data
  is told on landing, as the plan says.
- **The other unowned files in `services/` (`mvnw`, `.mvn/`, `.dockerignore`, Investigator "leaves
  out"): defer.** The plan's NOT DOING covers only paths outside `services/`, so these are an
  unrecorded gap, not something the plan chose to drop. Adding them to the "shared:" clause would be
  about 3 more words, but they are generated wrapper files that rarely change, and adding them now
  reopens a diff that is already done. *If we do nothing: the Maven wrapper and `.dockerignore` stay
  unowned; the worst case is two lanes bumping the wrapper version on the same day, and git would
  show that as a merge conflict.* Add one line to NOT DOING on the card; do not change the diff.
- **Wider audit (docs/contracts, docs/adrs, setup/, backlog/): stays deferred** as the plan says.
  Whoever owns which docs is already settled by other rules (contracts are their own card, ADRs go
  through a PR). That makes the risk lower than "unowned" suggests.
- **Root refresh in Done:** the root-refresh rule covers only `.claude/` changes, and this one is in
  `docs/process/`. It costs one command, so keep it; it is no reason to expand the card.

## Ceremony

Calling the core four plus an Investigator for a 2-line docs edit costs more than the edit. counsel.md
asks for "one second reader at least" on `docs/process/**` (line 38), and its "Not on S cards"
(line 45) points the other way (Investigator #12). The plan read the stricter of the two, which is
defensible, but the cost is now spent. My only ask: **one review round.** The plan's re-plan trigger
(round 3) is too loose for this card. If round 1 has no FIX NOW, merge.

Slope: flat. This removes a gap and adds no rule and no mechanism.

## Recommendation (ranked)

1. Merge as is after one clean review round.
2. Add to NOT DOING on the card: "Maven wrapper and `.dockerignore` under services/ stay unowned. If
   we do nothing: a rare wrapper-bump conflict that git shows." (A card note; no change to the diff.)
3. Optional, not in this card: put a calibration note in the synthesis that an S change to
   `docs/process/**` needs only the "one second reader" the rule already allows, so the next 2-line
   rules edit does not convene all four seats. This is a note, not a rule change, until it has
   happened twice.

What would change my mind: if Services or Data says the db-schema-tests line is wrong (for example,
Services runs those tests in its own CI job), drop that line instead of debating it, and open a
one-line card.
