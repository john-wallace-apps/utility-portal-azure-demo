# Journal

Append as you work: date and time started, card id with a one-line synopsis, issues found, useful
discoveries. Summary level. Newest at the bottom.

## 2026-12-05 (planning, Claude in claude.ai)

- Planned with John: PRD-lite, architecture, ADR-001 to ADR-007, contract drafts, process setup,
  board. UI design and whiteboard as Claude artifacts (links in `docs/implementation-handoff.md`).
- Decisions: lanes UI/Services/Data/Platform; Senior Counsel adopted; PR per card on a public repo
  (CodeQL and branch protection are free only on public repos); never-exempt class defined.

## 2026-12-05 (planning, Claude in claude.ai)

- Docker Desktop stays at 8 GB (John). Service Bus emulator dropped from the default local stack in
  favour of a real Basic dev namespace: new NIS-33, NIS-18 now depends on it. Architecture and
  handoff updated.

## 2026-12-05 00:58 (Platform, second session) NIS-2 (repo scaffold and local stack)

- Plan v1 on the card, John's additions as v2 (8 GB Docker with caps and per-lane profiles, real
  Service Bus Basic namespace, no container_name, JDK 21 per repo, trading-hours README section).
- Built: Maven parent + four health-only modules, Vite/React 18/MUI 9 portal with Vitest + MSW,
  compose stack (12 containers healthy, about 1.06 GB idle), `tools/dev/ports.sh` port map,
  `lane-stack.sh`, `bootstrap-worktree.sh`, `mvn` (JDK 21 launcher), `test-ports.sh`.
- Issues: no JDK 21 on the host (brew cask needs sudo; verified in a JDK 21 container meanwhile);
  MSW 3 option rename.
