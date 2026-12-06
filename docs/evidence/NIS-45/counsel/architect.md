# NIS-45 counsel: Architect (rules mode)

Material: card NIS-45 plan, commit cc7ad31 (wt/NIS-45) against origin/main, the Investigator's report.
Read 2026-12-05.

## My read

- **Right home, one copy.** lanes.md "The lanes" is the only holder of path ownership (Investigator
  claim 8). The change edits that table and nothing else. No second copy is created, and the plan's
  claim holds.
- **No seam crossed, no ADR needed.** service-security and test-support are internal Maven libraries,
  not one of the four contracts in `docs/contracts/`. Giving them an owner changes nothing in the
  architecture: architecture.md does not name modules, and a shared JWT library inside `services/` is
  a factoring choice. It is not a departure from ADR-005 or ADR-006. Azure (ADR-006): not touched.
- **Owner choices are right.** service-security decides authorization (never-exempt item 2). One
  owning lane is safer than a "shared, any lane edits" line like the one pom.xml has, so Services is
  correct. db-schema-tests tests grants, constraints and seed, which the Data row already owns, so it
  belongs there.
- **Consumers in another lane.** payment-processor (Data) depends on both Services modules
  (Investigator, "left out" item 1). I tried to make this a seam and it is not one: there is no
  contract between two halves, only a library and its user. CI runs the full reactor
  (`.github/workflows/ci.yml:37`, `tools/dev/mvn -B -ntp verify`), so a Services change that breaks
  payment-processor fails the PR. Writing "used by payment-processor" into the row would copy a fact
  that `services/payment-processor/pom.xml` already holds, and the copy would go stale. Leave it out.

## Challenging the frame

The card frames the gap as "two modules lack an owner". The Investigator's facts show more than
that: three modules from two cards (NIS-6 and NIS-16) landed with no owner, and three loose files
under `services/` (`.dockerignore`, `mvnw`, `.mvn/`) have none either. So the gap keeps recurring:
a new path under `services/` has no default owner.

The better shape I tried: make the Services row a **default owner**, "`services/` (except the paths
other rows name)". That is a reshape, not a new rule. It covers every future module and loose file,
and it would have prevented all three misses. The cost: a module Data adds is Services' until Data
lists it, and "Flyway migrations under every service" is one more exception to read. That is a
change to how ownership is read, not a one-line fix, and the S card did not plan it.

**Verdict: the frame holds for this card**, with one gap left inside its own scope. The plan's
NOT DOING excludes paths outside `services/` only. The three loose files are inside `services/` and
are still unowned after this diff.

Grade (`what-already-knows-this.md` §3): the concern has one holder (lanes.md), so the measured half
is absent. The RECURRING signal is present (3 misses from 2 cards). **MINOR**: fix it in the card.

## Smallest version that is right (about 1 line)

The diff as committed, plus `services/.dockerignore`, `services/mvnw` and `services/.mvn/` in the
Services row's existing "shared:" clause, next to `services/Dockerfile` and `services/pom.xml`. They
are build plumbing every lane's module rides on, the same as the two files already listed there.

## Slope

Flat. This removes a gap and adds no mechanism.

## Recommendations (ranked)

1. **Fix in card:** add the three loose `services/` files to the "shared:" clause. Otherwise the
   card's own scope is left incomplete. If we do nothing: a lane edits `mvnw` or `.dockerignore` and
   nobody's agreement is asked; the harm is low but the gap is known.
2. **Do not** add consumer notes ("used by payment-processor") to the row: they copy pom knowledge,
   and CI already enforces the coupling.
3. **Optional, John's call, not this card:** the default-owner reshape of the Services row. Card it
   only if a fourth unowned path turns up. If we do nothing: the next new module needs its creating
   card to remember the row, as these three did not.

## What would change my mind

- If CI did not build payment-processor alongside the Services modules, I would ask for a consumer
  line on the row, or a seam note. It does build them (ci.yml:37).
- If Services objected to owning a library that Data's money path depends on, I would propose
  co-ownership with agreement from both lanes. Nothing on the cards shows an objection, and NIS-21
  recorded the promise to Services.
