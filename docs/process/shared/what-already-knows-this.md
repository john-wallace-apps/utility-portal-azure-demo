# What already knows this: the premise check, the forest, and the scatter grade

**Compensates for:** plans and reviews that verify what a plan SAYS and miss what it leaves out; agents
that see each card but not the cluster of files they keep returning to; cost rules that price a fix by
"does it hit the user today", under which scattering always loses. **Sunset test:** for a quarter, plans
name their ignored sources and second holders without being prompted, and the periodic review finds no
new cluster.

Origin: Stocker TASK-1124 (2026-11-07). Retro-tested blind: every plan in Stocker's positions/orders
cluster graded MAJOR at plan time from 2026-10-19, each re-framing to the one-truth design the project
owner found on 2026-11-06; Shoebox's own retro matched (save state; persisted-props lists).

## 1. In the plan: what already knows this

For the concept the card touches, list:
- every **source** of the information (stream, read, event, file), how fast it is, and whether the
  design uses it; a design that ignores a valid source says why;
- every place that already **holds or decides** it (tables, fields, predicates, readers' own checks);
- every **inherited rule** the design obeys, with its reason. A rule whose reason an incident has
  contradicted is re-opened (a card or ADR), never worked around.

A re-plan starts again from this list, never from the last plan's frame.

## 2. The forest signals

Run `tools/forest/forest.py` (the project's `dev-practices.json` supplies its card ids, title sources,
areas and concerns) over the plan's area and files, 90 days. It prints:
- **HOTSPOT**: a file changed by many cards;
- **COUPLED**: two files changed by the same cards (at least half of the smaller file's cards): one
  concern split between them;
- **RECURRING**: a hotspot whose cards are mostly fixes, judged by card title;
- **SCATTERED**: a named concern (from the project's concerns list) present in many files.

## 3. The grade, and its answers

- **MAJOR**: BOTH 3 or more named places that hold or decide ONE concern (count per concern), AND a
  COUPLED, RECURRING or SCATTERED signal on the files that hold that concern. The measured half does not
  depend on who reviews; judgment alone graded one plan CLEAN and MAJOR in two runs.
- **MINOR**: either half alone. **CLEAN**: neither.
- A MAJOR is **encapsulated now** (its own stage) or **carded** (the encapsulation card, with its
  evidence, told to the project owner, who places it). A MINOR is fixed in the card, or carded if it is
  not this card's concern. Neither is a bare recorded gap; neither blocks landing.

**Extension points:** a project may add guards to the answers. Examples from Stocker: a fix that
unblocks the owner's live work goes first; on a money path, consolidation is its own behaviour-neutral
landing, with a moved guard proven by deleting it.

## 4. A concern spread over several files is a smell

Tells: similar changes scattered through the code; the same cluster revisited card after card; a side
table or a second definition beside an existing one; readers each re-deciding the truth; a fix that adds
a timer or a give-up; review rounds whose fixes cause the next round's findings; valid information
ignored. Consolidation that a MAJOR calls for is part of doing the ask right, never "blossoming", and it
deletes what it replaces. **A guard is not a smell:** a verify taken for a stated reason and a bounded
give-up that keeps the user's action from hanging stay; the encapsulation keeps them.

## 5. In review

A diff that adds a table, field or definition beside one that already holds that knowledge, makes
similar edits in several files, or adds a reader's own wait or check, is a finding, graded by §3. A
design finding is priced by what it costs the NEXT changes, with the forest numbers as its evidence.

## 6. The periodic architecture review

Monthly, run by the project's representative from the card `tools/review-card` files on the first working
day (and early when a NEW pair co-changes on 10 or more cards in 30 days: filed by hand with `--force`), per area: forest over 90
days, the flagged clusters read against §4, a ranked list of clusters by what they cost the next changes,
one encapsulation card per cluster in its owning lane, and the numbers as next month's baseline. If an
encapsulated cluster's numbers do not fall the next month, the review is ceremony: change it. Once a
quarter it also asks each adopted practice its sunset test.
