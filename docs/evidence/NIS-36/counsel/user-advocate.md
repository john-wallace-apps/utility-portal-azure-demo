# NIS-36 counsel: User advocate (plan mode)

Inputs: card at 7dcb7e1, code at b30eb01, Investigator's report (its corrections are taken as fact). Clock: Sat 2026-12-05 12:35 ET.

## My read

The customer, the ops clerk and the demo audience never see card-lock. My one question is whether this is the next thing, and the answer is yes, for two reasons:
- **John's words.** "2. yes" puts NIS-36 ahead of NIS-33 (dev Service Bus). The Platform queue's next demo-path card is NIS-21 (local gateway routes and Keycloak realm), ordinal 3400. It sits behind NIS-36 by John's ordering, and nothing on the card says it is starved.
- **It blocks merges today, not later.** Investigator #15: `tools` is already a required check on `main`. NIS-1 saw about 1 flake in 15 runs, and CI hit one on PR #6. Every lane's merge pays that. Each flake costs a re-run plus an agent puzzling over a red check it did not cause. Spread over four lanes and two days of merging, that is the demo path.

**Doing nothing costs** about 7% of PRs a red required check and a re-run, plus a rare lost card note on the real board. That is cheap but steady, and it lands on all lanes. Fixing it costs an S card: the plan says about 15 lines added and 30 removed, plus about 18 minutes of wall clock for the 50-run AC.

## The smallest version that is right (S, as planned)

Option 1 (lockf) is the right size. It deletes a mechanism rather than patching it. Investigator #5 found that shlock also reclaims on its own after about 1 s, a second path the plan had missed, which makes the case for removal stronger. My seat has no view on the kernel details. My concern is scope and time:

1. **Time-box it.** Plan, build, review, merge before NIS-21, aiming at about 2 hours of wall clock. If the fd form of lockf fails on the CI runner (Investigator #8, uncheckable locally), do not chase a Linux or alternate design. Stop and tell John. The fallback is "re-run on flake" while NIS-21 goes ahead. Nobody in the demo sees this.
2. **Keep the human-facing surface stable.** Lane agents and John are card-lock's users. Keep exit 75 and the "busy, run it again" wording: `/nis-implement` SKILL line 45 and `config.review.create` depend on them. Two behaviour changes need to be named in the PR Notes and in the rule-change notice to live lanes:
   - a directory at the lock path now exits 2 where it used to exit 75 (Investigator #10, the plan wrongly says "kept");
   - the BUSY message will no longer name a pid.
3. **Leave no confusing leftovers.** Delete the stale `.git/nis-card.lock` at root refresh, or say in the notice that it is inert. Update the header comment and the `ci.yml` line 61 comment (Investigator: both still describe shlock). A lane agent reading a shlock comment over lockf code is a confusing step.

## Slope

Downhill, the good direction: one deprecated dependency, about 25 lines of reclaim logic and a test hook go away, and nothing new is added. The danger is creep: a portability layer, pid reporting, or a Stocker back-port in this card. All are rightly on NOT DOING. The Stocker fork (Investigator: unchecked whether it has the same window) should be one line on the dev-practices inventory, not work here.

## Recommendation

Proceed with option 1 under John's AC #3 word, time-boxed as above. Run the 50-loop in the background while writing the PR, so it does not hold the lane. Then take NIS-21 next. Retiring cases 9 and 11 does not concern my seat, but it is a safety split for the synthesis to put to John (incident: NIS-1's put-back and pid-release guards).

## What would change my mind

- If a lane is blocked now waiting on NIS-21 (sign-in for the demo path), NIS-21 goes first, and the flake is handled by re-runs until tonight.
- If the build runs past about 2x the band, or into review round 3, stop. Park it in Later with "if we do nothing: re-run flaky `tools` checks".
