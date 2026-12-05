# NIS-3 counsel: Architect (plan at 1508e32), 2026-12-05

## Read

The plan crosses no contract seam (`docs/contracts/` is untouched) and stays in Platform's paths
(`.github/`, `tools/`, `docs/process/`, lanes.md:13). It needs no ADR: ADR-001 already says images are
built in CI, and this card builds no images. On Azure (ADR-006), CI runs on GitHub, so nothing here
assumes localhost; NIS-28 adds the OIDC deploy workflow next to it. The structure is sound. My
findings are about one home per fact, and about the frame of the ruleset.

## Frame challenge 1: test the tools where they run (this one holds against the plan)

The `tools` job runs on ubuntu-latest, then keeps a hand-copied skip list (shlock) for scripts that are
macOS-only by design. The Investigator found two more Linux gaps: BSD `sed -i ''` in
test-board-commit.sh:51,79, and the `ps -o lstart=` format in lanes.py:211,220, which has never been
run on Linux. Every one of these tools runs only on John's Mac. **Run the `tools` job on
`macos-latest`.** Standard runners are free on a public repo (my knowledge, not checked here). macOS
ships `/usr/bin/shlock`, so all the suites run, card-lock and board-commit included, and the skip list
and its copy of the NIS-1 note go away. That deletes a mechanism instead of adding one, and the job
then tests the platform the tools actually run on. Cost: a slower runner start, about 1 to 2 minutes.
`services` and `portal` stay on Linux, where Testcontainers needs Docker.

## Frame challenge 2: the ruleset binds no one who pushes (the frame partly holds)

The Investigator confirmed one collaborator, the admin account, and every agent pushes as that
account. With option (a), the admin role bypassing in mode `always`, direct pushes of code to main
still go through, with only a "bypassed" notice. Five non-PR code or doc commits have already landed
that way. What the ruleset does still bind:

- Dependabot PRs.
- The normal merge path. As far as I know (a guess, needs a docs citation), a bypass actor merging a
  red PR must tick "bypass" in the UI or pass `gh pr merge --admin`, so an agent's plain `gh pr merge
  --squash` is refused while checks are red. That is real value.

The better shape is **(d): a deploy key as the only bypass actor**, used only by board-commit.sh,
with the admin role not on the bypass list. Then a stray `git push origin main` of code is refused,
and only the board path skips the PR. Rulesets accept deploy keys as bypass actors (again my
knowledge, needs a citation). Costs:

- one gated setup step for John (add the key, keep it out of the repo: never-exempt class 1);
- about a five-line change to board-commit.sh (`GIT_SSH_COMMAND`), a script with four review rounds
  behind it;
- the wrap-up handoff path and ad-hoc chore commits must use board-commit.sh or a PR.

I would not build (d) inside this M card. **Do (a) now, and put (d) to John as a follow-up card.**
Write ruleset.md honestly: "stops accidents, outsiders and red merges; does not stop the admin
account pushing directly". "Main is protected" must not be overclaimed in the demo talking points
(NIS-31). If we do nothing: any agent can still push code to main without review, as five commits
already have.

## One home per fact (MINOR, fix in the card)

- **Maven invocation.** The plan names `tools/dev/mvn` as the source, then calls `services/mvnw -f ...`
  directly. Call `tools/dev/mvn -B verify` so local and CI share one entry point (its header already
  provides for CI).
- **Node version.** 24 is unsourced, and README:24 says 20.19+ or 22.12+. Give the version one home:
  a `.nvmrc` (or `engines`) read by setup-node's `node-version-file`, with README pointing at it.
  `apps/portal/` is the UI lane's path, so a repo-root `.nvmrc` (Platform) avoids a cross-lane edit.
  Java 21 in setup-java is a second copy of the pom's version, but the enforcer `[21,22)` fails loudly
  on drift, so leave it.
- **Required check names live in two places**: the workflow job names and the ruleset JSON. That
  cannot be avoided. Put a comment above each job ("a required check in .github/rulesets/main.json;
  renaming it blocks every merge"), because NIS-28 will add workflows beside these.
- **Home of the JSON.** `docs/process/rulesets/main.json` is configuration, not process. Put it at
  `.github/rulesets/main.json`, with `docs/process/ruleset.md` as the prose. The live setting is the
  truth, so ruleset.md's verify step should diff `gh api .../rulesets/<id>` against the file.
- **Squash-only now has two holders**: the ruleset's `allowed_merge_methods` and the repo's
  `allow_merge_commit` and `allow_rebase_merge`, both true. Name one in ruleset.md (the ruleset) and
  leave the repo settings alone.

## Smaller point: Dependabot `docker` with no image build

`services/Dockerfile` is the artefact that ships to Azure, "the same image runs locally and in Azure".
CI never builds it, so a Dependabot base-image PR goes green without testing anything. Smallest fix:
one `docker build --build-arg MODULE=account-service services/` step (no push). Otherwise, say in NOT
DOING that NIS-28 closes it. If we do nothing: a broken base-image bump merges green and fails on
Monday's deploy.

## Grade

The "skip list" concern has one holder on the Linux runner, and none on macOS. The "merge gate" has
four holders (nis-implement §8, reviewer.md, card-review.md §3, CLAUDE.md), but they agree and none
changes, and `.github/` has no history signals, so the measured half is missing. **MINOR** (one half:
the place count). Fix in the card.

## Smallest right version

The plan as written, plus:
1. `tools` on macos-latest, with no skip list;
2. CI calls `tools/dev/mvn`, and the Node version comes from one file;
3. the JSON at `.github/rulesets/`, with honest wording on the bypass.

These add about 10 to 20 lines net and stay inside the M band. Slope: flat. It adds one concern with
a clear home (`.github/`) and removes a copied list.

## Recommendation

Approve with the three changes above, ranked. Put option (d) to John as a later card, alongside his
gated choice of option (a).

## What would change my mind

- If macOS runners are not free, or are much slower, on this repo: keep Linux and the skip list, but
  also skip or fix the `ps` and `sed` cases.
- If rulesets do not accept deploy keys as bypass actors: (d) falls away, and (a) plus the process is
  the honest ceiling.
