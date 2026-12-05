# utility-portal-azure-demo — agent rules

A four-day build (Sat 2026-12-05 to Tue 2026-12-08) of a utility self-service portal on Azure, for
John's interview prep. Read first, in this order: `docs/implementation-handoff.md` (context, decisions,
Definition of Done), `docs/product/prd.md`, `docs/architecture/architecture.md`, `docs/contracts/`.

Process comes from John's dev-practices (`dev-practices.json` pins the release; the shared copies live
in `docs/process/shared/` and `.claude/rules/`, synced by `dp-sync`, never edited in place). This file
holds this project's local settings and rules, and points at the shared ones.

## Messages to John

The rules are `.claude/rules/messages-to-john.md` (loaded in every session). Local settings:

- **Context limits (rule 5): start limit 200k tokens, ceiling 350k** (as Stocker and Shoebox).
- **Gated steps**, which still need John's word after he has said to take a card:
  - creating Azure resources that cost money beyond free tiers and trial credit, and `azd up` the
    first time in a session; deleting any Azure resource or resource group;
  - changing GitHub repository settings, rulesets or secrets;
  - changing a ratified contract (`docs/contracts/`), which is its own card;
  - over 1,000 lines before code, or code past about 2x the planned band mid-build;
  - a review round past round 3.

## Senior judgement

The frame is `docs/process/shared/senior-judgement.md`: lenses that give reasons, not gates that give
verdicts; push back on John too; the good-enough stop test. Read it before any plan or review verdict.
This project's lenses:

- **The deadline is real and the demo is the product.** Calendar time and John's attention are the
  scarce resources. Prefer the smallest version that demos the point; record the rest as a gap with
  "if we do nothing: <one line>".
- **Azure hands-on is goal one.** Never replace an Azure service in scope with a local shortcut in the
  Azure build without saying so; the local stack exists to prove the code first (ADR-006).
- **Contracts first, then parallel lanes.** A lane never builds across a seam that is not ratified.
- **Fake brand, sample data.** "Demo Utility Co." only. Never imitate a real utility's name, logo or
  look, and never use real customer data.

**The never-exempt class** (one occurrence is ruinous, so likelihood never defers it; its one home with
the flagged paths is `docs/process/card-review.md` §1):
1. a secret in code, logs, the repo or its history;
2. any way around authorization: a customer reaching another account's data, or a non-`ops-admin`
   reaching an ops endpoint or screen;
3. a payment posted twice, or a payment row lost without an outcome;
4. customer data (names, addresses, emails) leaking across accounts or into logs or events.

**Rules change while you run.** A running session does not reload this file or the skills. Whoever
lands a change to `.claude/**` or `docs/process/**` tells the live lane holders (the roster), and each
re-reads the changed file before its next plan or build step.

## Lanes and the board

Lanes, seams, the roster and handoff: `docs/process/lanes.md` (the one home). In short:

- **Four lanes: UI, Services, Data, Platform.** One agent session per lane. Board columns are the
  lanes, then `In Progress`, `Done`, `Later`; a card's `assignee` is its lane (`ui`, `services`,
  `data`, `platform`) and stays when the card moves.
- **Queue = ordinal within the lane, top is next.** `tools/board/ready.sh <Lane>` lists the lane's
  cards whose dependencies are all Done, in queue order.
- **Dependencies are written backwards** (Shoebox's rule): a card's `dependencies:` lists only the
  cards that block it, never what it unblocks. A card that blocks others says so in its description's
  first line ("Blocks: …") as a courtesy; the graph is the `dependencies:` fields.
- **WIP limit: one card In Progress per agent.**
- **Every card edit runs under `tools/board/card-lock`** (`backlog task edit`
  rewrites the whole file, so two edits seconds apart lose the first). Always pass `--plain`.
- **Card text through a quoted heredoc**: `-d "$(cat <<'EOF' … EOF)"`. Backticks and `$(…)` inside
  double quotes RUN.
- **Reserve a new card's id on `main` first, with a stub, then write the content** (Shoebox
  "Concurrent agents" §2): let the CLI pick the id, write to the path it PRINTS, push the stub at once.

## Worktrees, PRs and landing

- **Every card is built in its own git worktree**, never the shared root:
  `git worktree add ../wt/<NIS-N> -b NIS-N-<slug> main`, then `tools/dev/bootstrap-worktree.sh` (NIS-2).
- **One PR per card**, title `NIS-N: <type>(<scope>) – <summary>` (conventional commits; commits on
  the branch use the same prefix). PR body sections: Summary, Changes, Testing Performed,
  Screenshots/Videos, Notes.
- **Review before merge:** one independent reviewer agent (`.claude/agents/reviewer.md`; the procedure is `/nis-implement`),
  per `docs/process/shared/code-review.md` and `docs/process/card-review.md`. Findings and written
  dispositions go on the card. The reviewer also reads the PR's CodeQL alerts.
- **Merge when:** review has no open FIX NOW, CI and CodeQL are green, and the card's Definition of
  Done holds. The author merges (squash) and marks the card Done in a board commit on `main` naming
  the PR number. **John reviews once per milestone**, across the milestone's merged cards.
- **Board commits go straight to `main`** (no PR) and every push retries on reject:
  `for i in 1 2 3; do if git push origin HEAD:main 2>&1 | grep -q rejected; then git pull --rebase --autostash origin main; else break; fi; done`,
  then confirm the FILE reached origin: after a fetch, `git diff --quiet origin/main -- <file>` and an
  empty `git status --porcelain -- <file>` (never "HEAD equals origin/main": a failed commit passes
  that). Add and commit board files by path (`git add <file> && git commit -m "…" -- <file>`): the
  root's index is shared by every lane.
  Never swallow git's output (`| tail -1` hides a rejection). A bulk board edit across many cards
  goes through a PR.
- **Whoever lands a change under `.claude/`** refreshes the shared root checkout the safe way
  (`git -C <root> fetch origin main && git -C <root> merge --ff-only origin/main`, then read
  `rev-parse HEAD` back), because every session loads skills and this file from the root.

## Plan before code

Every card gets a plan on the card before the first line of code: the fields of
`docs/process/shared/card-plan.md` (S cards may omit goal, options and conflicts). A design decision
the plan did not cover is a stop-and-re-plan. **Convene the Senior Counsel** when
`docs/process/counsel.md` says so: every contract card, every M-or-larger card, every seam, every rule
change.

## Testing (one risk flag)

The rule is `docs/process/shared/code-review.md` "When it runs"; this project's flagged paths are in
`docs/process/card-review.md` §1.

- **Flagged** (auth and roles, account scoping, payment posting and idempotency, the outbox, anything
  that writes customer data, secrets handling): tests before or alongside the code, edge cases
  (boundaries, partial failure, duplicates, retries), and **prove each guard by deleting it and
  watching a test fail**.
- **Unflagged**: tests at completion, happy path and known failures. A display-only change may be
  verified by driving the real app.
- Java: JUnit 5, Mockito, **Testcontainers** for Postgres and Kafka (no H2, no embedded broker).
  Portal: Vitest + React Testing Library, MSW. End to end: one Playwright test of the move flow,
  recorded as a video for the PR (NIS card in the Platform lane).
- Never weaken or delete a test to make it pass. The coverage target is relaxed for this sprint (see
  the README); do not chase a number.

## Evidence

`docs/process/shared/evidence.md`. For this project, above all: **a green deploy is not evidence.**
After an Azure deploy, ask which component answered (read the container's revision and logs, call
`/actuator/health` through the gateway with a real token, read the Event Hubs consumer group's lag),
never "the pipeline was green". An unauthenticated probe cannot see an authentication failure.

## Configuration and secrets

- Every endpoint, credential and feature switch comes from environment configuration; the same image
  runs locally and in Azure.
- Locally: `.env` (gitignored) from `.env.example`. In Azure: Key Vault and managed identities; no
  connection strings in app settings.
- Log ids, never names, addresses or emails.

## Docs

- Where things go: `docs/README.md`.
- **ADRs** (Nygard format) in `docs/adrs/`, numbered highest + 1, gaps never filled, authored on a
  branch through a PR.
- **`docs/journal.md`**: append as you work (date and time started, card id and one-line synopsis,
  issues found, useful discoveries). Summary level. Commit it with the card's PR.
- **`docs/knowledge-base.md`**: learnings worth keeping (techniques, gotchas, Azure quirks,
  communication preferences). Update during implementation.
- When a contract or the architecture changes, the card updates the doc in the same PR.

## Definition of Done (every card)

1. The plan's scope is met and its acceptance criteria are checked on the card.
2. Tests to the risk flag pass locally and in CI; CodeQL has no open high or critical alert from this
   change.
3. Independent review recorded on the card, every finding dispositioned, no open FIX NOW.
4. Docs, journal and knowledge base updated where the card changed them.
5. PR merged; card Done in a board commit naming the PR.
6. For UI cards: a screenshot or Playwright video in the PR.
