# NIS-3 counsel: User advocate (plan at 1508e32), 2026-12-05

Seat: the customer, the ops clerk, and the demo audience. NIS-3 has no customer or clerk screen, so it
comes down to two questions: what the interviewers see, and what it costs John's attention.

## Read

- **It is the next thing.** Handoff §4 and the PRD milestone table (prd.md:102) put "scaffold, CI and
  contracts landed" on Saturday. PRD:53 names this card's whole scope as the governance story, and
  NIS-31 (demo script and talking points) plans to show "CodeQL" in GitHub. Nothing on the demo path
  is more urgent for Platform. NIS-28 (deploy pipeline) waits on it.
- **The secret-scanning ask is moot, and that is good news for the demo.** Investigator claim 1:
  secret scanning and push protection are already **enabled**. Remove that NOT DOING item and the ask
  to John. One gated question fewer. The demo can still say "push protection is on", which PRD:54
  promises. (Not my seat, but worth a line: Dependabot *security updates* are off while alerts are
  on. If John wants "Dependabot opens fix PRs" as a talking point, that is one more toggle in the same
  gated question. Otherwise leave it off.)
- **"Main is protected" must be said truthfully in the room.** Investigator: john-wallace-apps is the
  only actor, and every agent pushes as that account. With option (a), admin bypass `always`, the PR
  and check rules bind nobody in this repo except Dependabot. If an interviewer opens the ruleset and
  sees the bypass, an overclaim looks worse than an honest limit. Option (a) is still right; (b) costs
  the four days. But ruleset.md, and later the NIS-31 script, should give one line to say:
  "the ruleset stops outsiders and accidents; board commits bypass by design; code goes through PRs by
  process, and that process is shown in the PR history." Said that way, it is a strength.
- **AC #5's evidence vanishes if the PR is only closed.** The planted-alert PR is the most
  demo-worthy thing on the card ("CodeQL caught SQL concatenation"). Keep the closed PR's number and a
  screenshot of the alert in `docs/evidence/NIS-3/`, so NIS-31 can link it on Wednesday without
  planting it again. This costs minutes.
- **Dependabot will open PRs on Saturday, not "weekly".** A new config usually runs at once (I am
  going on GitHub behaviour I know, not on a doc fetched today). Four ecosystems, grouped, up to 2
  each, means a burst of PRs, possibly a Spring Boot or React *major* bump, in the week the demo
  depends on a stable build. The plan does not say who handles them. That costs John's attention, and
  a pile of red Dependabot PRs is what an interviewer sees on the repo's PR tab.

## Smallest version that is right (still M; about +10 YAML lines, 1 doc paragraph)

The plan as written, with these changes:
1. **Drop the secret-scanning ask**, and fold any remaining repo toggles into the single gated ruleset
   question to John.
2. **Dependabot: ignore semver-major updates** (`ignore: update-types: ["version-update:semver-major"]`
   per ecosystem). Add one rule in ruleset.md or the card: Dependabot PRs that are green may be merged
   by Platform after review; red ones wait until after 2026-12-09. If we do nothing: a major bump PR
   sits red on the PR tab, or an agent spends hours on a Spring Boot migration mid-sprint.
3. **Keep the AC #5 evidence** (PR number and screenshot), and add one honest sentence about the
   bypass in ruleset.md for NIS-31 to reuse.

## Slope

Flat. It is config plus one doc, and nothing in it is invisible to the demo. The `tools` CI job is the
only part nobody will see on Wednesday. It is cheap, and it is a required check, so if the Linux `ps`
format breaks it (Investigator claim 13), it blocks every PR. Read it on the first run before John
applies the ruleset (the plan already says so). If it is still flaky then, make it non-required
rather than spend time on it.

## Recommendation

Proceed with the plan, with changes 1-3. For the bypass, recommend option (a) to John, with the
honest-wording line.

## What would change my mind

- If GitHub shows ruleset bypasses as visible "bypassed" entries in Rule insights, the admin bypass is
  itself a demo prop ("every board commit is logged as a bypass"), and change 3's wording gets
  stronger. I have not checked this.
- If John wants Dependabot majors visible as a governance signal, drop change 2's ignore and accept
  the noise.
