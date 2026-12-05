# Knowledge base

Learnings that will help later: techniques, gotchas, Azure quirks, communication preferences. Add
during implementation; group by topic.

## GitHub

- Code scanning (CodeQL) and branch protection/rulesets are free on public repositories; on a free
  private repository neither is enforced. That is why this repo is public.

## Azure (from planning; verify as you go)

- Event Hubs speaks the Kafka protocol on 9093 (Standard tier and up); producer/consumer APIs only.
- The Service Bus and Event Hubs emulators run in Docker; Service Bus needs SQL Edge and lots of RAM.
- APIM self-hosted gateway needs a Developer or Premium instance; not useful for local dev here.
- Blob SFTP is billed hourly while enabled.

## Process

- John: messages follow `.claude/rules/messages-to-john.md`; card ids always with a parenthetical
  summary; questions last, numbered, each with a recommendation.
- Lane tools run by path (`tools/lanes/claude-lane`), never from `~/.local/bin`: those links serve
  Stocker. The roster is `~/.claude-data/utility-portal-azure-demo/` (NIS-1).
- `tools/board/card-lock` keeps its lock in the git common dir (`.git/nis-card.lock`), so the root
  checkout and every worktree share it; a busy lock refuses after 30 s with exit 75: run it again.
- `tools/board/ready.sh <Lane>` treats a dependency id with no card file as not Done and names it on
  stderr; empty output means nothing in the lane is unblocked.
- A session started before `.claude/agents/*` landed does not have those agent types; spawning one
  silently becomes general-purpose. Spawn general-purpose with "follow .claude/agents/<name>.md".
