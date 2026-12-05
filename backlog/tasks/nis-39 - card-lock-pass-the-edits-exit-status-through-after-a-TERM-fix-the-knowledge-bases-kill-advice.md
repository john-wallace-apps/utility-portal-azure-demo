---
id: NIS-39
title: >-
  card-lock: pass the edit's exit status through after a TERM; fix the knowledge
  base's kill advice
status: Later
assignee:
  - '@platform'
created_date: '2026-12-05 18:26'
updated_date: '2026-12-05 18:26'
labels: []
dependencies: []
ordinal: 20000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: flagged (the board lock). Size S. Counsel: no (S). Follow-up to NIS-36 (card-lock moved to a kernel lockf), from its review round 2 (findings R2-2 and R2-4). John, 2026-12-05: "2. yes" to carding these together.

**1. Exit status after a TERM.** card-lock traps INT/TERM/HUP with `trap 'exit 130'`, so a TERM aimed at card-lock alone holds the lock until the edit ends (correct), then exits 130 even when the edit succeeded. The header promises "the command's own status". If we do nothing: a caller that TERMs card-lock alone, stays alive and retries can append a note twice (duplicated, never lost).
Fix: `trap ':' INT TERM HUP` (NIS-36's reviewer showed the lock still holds and the status passes through), and flip test case 16's assertion to expect the command's status.

**2. Knowledge-base kill advice.** docs/knowledge-base.md says to kill the whole process group, not the wrapper. A SIGKILL of the group can kill `backlog task edit` mid-write and truncate a card (recoverable from git). Reword: send TERM to card-lock (it waits for the edit), and avoid SIGKILL during an edit.

**Optional, same card:** case 16's fixed `sleep 0.4` before the TERM. Poll for a "started" marker instead (round 2's R2-1), so the test cannot flake on a slow runner.

Do not take before the demo (Mon-Tue) unless John says so.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Case 16 asserts that a TERMed card-lock exits with the edit's own status, and still holds the lock until the edit ends
- [ ] #2 The knowledge base's kill advice says TERM card-lock, never SIGKILL during an edit
- [ ] #3 The trap change is proven by deletion
<!-- AC:END -->
