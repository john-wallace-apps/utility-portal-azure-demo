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
