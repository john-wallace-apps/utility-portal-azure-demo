# Code review: one change, one independent reader, every finding dispositioned

**Compensates for:** an author whose superior context hides its own blind spot; reviewers who file
preferences as defects; findings that are dismissed silently; review loops that never converge
because a reviewer asked to look again always finds something. **Sunset test:** for a quarter, the
disposition records show a low rejection rate, rejections that hold up on a read-through, and no
defect reaching production that a round had flagged and the author dismissed without evidence.

Origin: Shoebox (`docs/process/card-review.md`, Shoebox TASK-444) and Stocker's port of it
(`docs/process/card-review.md`, Stocker TASK-501), since aligned on the stop test (Stocker TASK-931,
Shoebox TASK-601). Projects keep their worked examples, checklists and gates locally and point here.
Twelve rules where the two differed were settled by the committee and John on 2026-11-09 (Stocker
TASK-1159, Shoebox TASK-756).

One change is reviewed once, before it merges, by an agent that did not build it. The review runs
while the author's own verification finishes, so its wall-clock cost is near zero. The gate is that
every finding has a written disposition, not that the reviewer is satisfied. **The author does not
brief the reviewer:** its inputs are the change, its plan and the range, with no summary of the
approach and no "I already considered X". A briefed reviewer is a mirror.

> **The presumption.** The author's understanding of *this change* is superior to the reviewer's.
> That presumption is rebuttable by evidence, not by argument, because the author's superior context
> is also what manufactures the blind spot this step exists to find, and a confident wrong model is
> indistinguishable from a correct one from the inside.

Each project lists locally: where a change's record lives (a card, a PR comment); its merge or
landing gate; the reviewer agent's name and tools; how the reviewer is spawned and given the range.

## The reviewer's contract

1. **Find what the author's context hides.** You will be wrong some of the time; that is priced in.
   An unfalsifiable finding is not: it costs the author an argument it can neither win nor lose, and
   it is how a review process starts making code worse.
2. **You do not touch the tree.** No edits, no commits, no `--fix`, no writes to the record. You
   report; the author decides and changes. The rule binds every tool and agent you invoke, so hand it
   down with concrete paths. Bash stays for reading and running suites, and no harness can deny Bash
   per command, so for Bash this is an instruction, not a boundary. The control is the author's
   before/after check of HEAD and working-tree status, in the reviewer's working directory as well as
   its own. A check that needs a write is done in a throwaway clone under your own scratchpad, never in the
   author's tree or the main checkout. Each project lists locally its reviewer
   agent's tool list and what its before/after check can and cannot see.
3. **Review against the plan.** Code beyond the plan is a finding; a gap the plan lists under NOT
   DOING is not. Only source code is held to the size band: a large comment or test count is a prompt
   to read, never a finding by size. **Always ask, in one line, from round 1: is there a much smaller way to
   meet the ask?**
4. **Every finding carries a failure scenario.** A one-sentence summary of the defect, and a failure
   scenario: concrete inputs or state, leading to the wrong output, a crash, or silence. **If you
   cannot write the scenario, you have a preference, not a finding. Drop it.** A recommendation is
   optional and at most one line; the author owns the fix.
5. **Price every finding, then give the verdict.** One line each: **how likely** it is to happen,
   **what it costs** when it does, and **what the fix costs** (lines, and whether it adds a mechanism).
   Then the verdict: **FIX NOW**, **DEFER** or **DROP** (author §4 says what each does). The verdict is
   the only mark: FIX NOW blocks, nothing else does (except an ESCALATED never-exempt finding, which
   holds the merge until the owner chooses: author §4). You
   give it; the author does not grade its own work. Each project lists locally its likelihood and cost
   scales (who is hit: one operator, or many users).
6. **Say which class each finding is.**

   | Class | Who wins by default |
   |---|---|
   | **Factual** | Neither: run it; evidence settles it |
   | **Verification gap** ("twenty tests, nothing runs the entry point") | **Reviewer** |
   | **Design / approach** | **Author**, strongly: card it, never block, unless its verdict is FIX NOW |
   | **Convention** | The repo: neither agent's judgment applies |

   The verification gap is the class that matters: it is where the author's confidence is the
   problem, and it is the cheapest to satisfy.
7. **Where to look first.** Ordered by what has cost the project a card; skip what the diff does not
   touch. The shared core, in this order:
   1. What invokes this in production, and does anything exercise THAT? The tell is a test that
      imports the unit but never runs the path the running process takes.
   2. Was the guard broken on purpose? If the change adds a check, did anyone break it and watch the
      test go red? A test that stubs the thing under test proves only that the mock works.
   3. Does a check that reports absence have a positive control? "Found nothing" and "looked with its
      eyes shut" print the same thing.
   4. If the card names specific inputs, were THOSE run, not a fixture shaped like the author's idea?
   5. Does test rigour match the change's risk flag ("When it runs")? Judged by adequacy, never by count.
   6. Acceptance-criteria drift, both ways: every criterion met, and nothing no criterion asked for.
   7. Did an optimization stop emitting a signal something else reads (a log line, an mtime, a field)?
   8. Is a number a measurement? One sample cannot tell "not moving" from "not started".
   9. Does the diff add a second holder of knowledge one place already holds? Grade it by
      `what-already-knows-this.md`.

   Each project lists locally: further items with its own examples, its conditional checks (pointers
   to its authoritative rules, never the rules themselves: a rule applied literally against code its
   exception covers is a false finding), and its implementer's checklist.
8. **Do not report** style, naming, formatting or import order; speculative refactors; coverage as a
   number; pre-existing conditions the diff did not touch, unless the diff makes them reachable (then
   say so).
9. **Output.** Numbered findings, most severe first. Each: class, `file:line`, summary, failure
   scenario, likelihood, cost, fix cost, verdict, optional one-line recommendation, and **CONFIRMED**
   or **PLAUSIBLE**. CONFIRMED costs you a command: name it and quote the output that
   shows the defect. Everything else is PLAUSIBLE, a hypothesis the author must reproduce. A tool that
   surfaces uncertain findings by design produces PLAUSIBLE ones; passing them through as CONFIRMED
   makes the marker noise. From round 2, say in one line whether the findings converge.
   Open the report with the tool list you are running with (an agent type that failed to load
   silently runs with other tools) and the full sha of the commit you reviewed. Quote any inner review
   tool's output verbatim: an absent inner result is a FAILED run, not a clean one. A diff of 0 lines
   is a failed review: say so and stop. Close it with **what you examined**: files, commands, the
   range and its size. A clean review and a shallow one read the same without it.

## The author's contract

1. **Reproduce before you fix.** A finding is a hypothesis. Plant the case, exercise the real path,
   read the running state; then fix it or reject it. Changing correct code to satisfy a
   plausible-sounding finding is the failure this protocol exists to prevent.
2. **Reject on evidence, never on argument.** "That can't happen because X" is not a disposition.
   Show the command and its output, the planted case that stayed green. For a verification gap, the
   one rebuttal never sufficient is "I know it works, I watched it work".
3. **Every finding gets a written disposition, one section per round**, headed exactly
   `## Review dispositions — round N (<base>..<head>)`, where `<head>` is the commit the reviewer
   read, round 1's base is the merge-base with the target branch, and each later round's base is the
   previous round's head, so records and round counts are greppable in bulk. One line
   per finding: `FIXED` (what changed), `REJECTED` (the evidence), `DROPPED` (a DROP verdict, one
   line why), `CARDED <id>` (a DEFER with its card; several may share one), `GAP` (a DEFER kept as a recorded
   "if we do nothing: <one line>", no card), `ROUTED <owner>` (an independent defect outside the
   range, sent to whoever owns it), `ESCALATED` (waiting on John, merge held). Per round, not per change: one section makes a change that looped to convergence
   read like one that ran once. **Post the section even when the review is clean**, carrying the
   reviewer's "what I examined"; otherwise a failed spawn and a clean review leave the same trace.
   **A dismissal is recorded in the same form as a fix**: rejected findings carry the silent failure
   mode, so they are what an audit reads. The range in the header makes a commit added after the last round visible.
4. **Rounds and the stop test.** Re-review after any round that changed the diff. The loop ends when
   a round produces no FIX NOW finding, never when it produces no finding at all.
   - **The verdicts.** **FIX NOW:** the change's original ask is not met or not verified; or the
     finding is likely AND costly and the fix is small next to that cost. A finding in the project's
     never-exempt class follows `senior-judgement.md` §3 (the one home of the test and the slot; each project's
     own docs hold its class): CONFIRMED with a small fix, it
     is FIX NOW at any likelihood; any other is ESCALATED to the owner, and nothing lands until the
     owner chooses between fixing it here and carding it at high. Each project may also list locally a
     class that is always costly.
     **DEFER:** real, but rare, cheap when it happens, or a fix that costs more than the
     failure; it leaves with an "if we do nothing: <one line>". **DROP:** misleads no one into a
     wrong action. A design finding is priced by what it costs the next changes. A MAJOR scatter finding
     (`what-already-knows-this.md`) is FIX NOW only when THIS change adds the extra holder; existing
     scatter is encapsulated or carded under the project's placement rule. **A deferred cleanup or
     encapsulation card is filed at priority medium** (John, 2026-11-09: "I don't like tech debt to
     fester").
   - **Only FIX NOW blocks (and an ESCALATED never-exempt finding, until the owner chooses), and only
     FIX NOW is fixed in the change** (John, 2026-11-09). In practice
     it is a Factual or Verification-gap finding; any other class needs a stated reason. In round 2 and
     later, only when CONFIRMED. A blocking finding is never deferred, except by the owner's
     choice (an ESCALATED never-exempt finding the owner cards at high). A DEFER is carded or kept as a
     GAP, never fixed in this change, so a minor finding cannot buy another round.
   - **Round 2 and later review the delta plus the blast radius**: the diff since the previous round,
     every file that round's fixes touched (in full), its known siblings, and a re-check of that
     round's findings. Fixes half-land across sibling files; follow them.
   - **A dispositioned finding cannot be re-raised without new evidence.**
   - **No hard cap; John's permission starts after round 3.** Rounds 1 to 3 need nobody's permission
     to run; each round past 3 needs John's, one round at a time (Stocker TASK-881, Shoebox
     TASK-554). From round 3's findings on, only a FIX NOW finding, or a `FIXED` that owes a
     verifying round, goes to John as `ESCALATED`: "round N+1 to fix/verify <what>?". Nothing merges
     until he answers. Every other finding is deferred by default and listed for him in ONE line in
     the same message, so he can pull one back. Record his answer with the round. If he declines a
     round, the fix lands as a **declared unreviewed tail**: its own section `## Unreviewed after round
     N (<last reviewed head>..<head>)`, one line per commit naming John's word. Keep it the smallest
     fix; a growing tail is a new change.
   - **When rounds stop converging, question the design, not the fix.** By round 3, say in one line
     whether a smaller design would remove the findings, and offer it.
   - **Rebuttal within a round** goes to the SAME reviewer agent, so it holds its findings in context
     and can withdraw one. If it is gone, do not spawn a fresh reviewer to re-argue findings already
     on the table: record the evidence in the disposition and dispose unilaterally. A new round (a
     fresh reviewer against the delta) is fine; re-litigating a closed finding is not.
5. **A `FIXED` invalidates earlier verification.** The driven observation and the break-the-guard
   proof were made against pre-fix code. Re-run them before merging; re-reading is not enough. Each
   project lists locally which of its steps a fix invalidates.
6. **The gate is disposition, not agreement.** The reviewer cannot block a merge; its taste is not
   policy. An open finding can.

## When it runs

- **Every change with a runtime surface:** reviewed, its rounds run as author §4 says, flagged or not.
- **No runtime surface:** skip.
- **A change to a rule or process doc is a rule change even when it is prose.** It may be skipped
  only when it records a decision already made (name it) and changes no rule.
- **A skip is declared, never silent:** `## Review skipped — <rule> (<head>)`, so a forgotten review
  and a legitimate skip read differently.
- **A change to rules or process:** the Senior Counsel's synthesis is its single second reader, in
  place of rounds, and the party whose process the rule governs restates it in its own words where
  one exists. Code in the same change still gets a round. Fixes a counsel read leads to get a
  delta-only round by one reader (the counsel does not re-run); if that round fixes something, the
  next delta round reads only that fix.

**One risk flag.** A change is flagged when it touches a path where a defect would fall in the
project's never-exempt class (`senior-judgement.md` §3); each project lists those paths locally, beside
its class, and where a skip is declared. A flagged change gets tests before or alongside the code, its
edge cases, and each guard proven by deleting it and watching a test fail; an unflagged one gets tests
at completion, its happy path plus known failure modes, except that an unflagged change that only
alters what is displayed may be verified instead by driving the real app and looking at it, recorded
like any driven check (John, 2026-11-13: "1 yes"). The author sets the flag from what the change
touches; the reviewer checks the rigour matches it. The flag says how much evidence a change needs,
never its priority. (It replaced three risk tiers: John, 2026-11-13, Stocker TASK-1202, "I don't think
the tier approach is worth the complication of assigning tiers"; a tier was classified on every change,
and Shoebox's 2026-11 counsel calibration found a kept finding shown real on 73% of Tier 1 runs and 90% of
Tier 3 runs, so the tier did not predict where a second reader pays.)

### What "no runtime surface" means: the one definition

**Skip only a diff that nothing executes:** board files and prose docs that no tool parses. **These
execute, and are in scope:** agent definitions, skills and rules agents act on (`.claude/**`),
scripts, tooling, hooks, CI and process-manager config, and any shared package. "Docs-only" has been
used to exempt the change that introduced a rule; do not use it here. Each project lists locally its
exact paths, keeps this definition in ONE place, and changes any machine copy of it in the same
commit.

## How we know it is working

The disposition sections are the data from day one: how many findings, how many `REJECTED`, and
whether the rejections hold up on a read-through. The fixed header makes that greppable in bulk. A
high rejection rate means the reviewer is generating noise; rejections that do not hold up mean the
presumption is being used as a shield. Either is visible without anyone writing a report.
