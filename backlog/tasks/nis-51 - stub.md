---
id: NIS-51
title: >-
  Split a Deploy lane off Platform: board status, lanes.md row, CLAUDE.md, move
  the Azure chain
status: In Progress
assignee:
  - platform
created_date: '2026-12-06 02:45'
updated_date: '2026-12-06 02:46'
labels:
  - sat
dependencies: []
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform (docs/process/**, .claude/**, backlog/config.yml). Rule change: counsel in rules mode; size S. Taken before NIS-48.
John, 2026-12-05 (relayed by the Coordinator, pasted by John into Platform's session): "yes" to splitting a Deploy lane off Platform for the Azure chain.
Ask (Coordinator's list): 1. backlog/config.yml: status Deploy after Platform. 2. lanes.md: a Deploy row, assignee deploy, owning infra/, azure.yaml and the deploy workflow NIS-28 adds under .github/workflows/; Platform keeps CI, compose, local/, tools/, .claude/, docs/process/; drop the "Deployment sits inside Platform until Monday" line. 3. .claude/CLAUDE.md: four lanes -> five, with Deploy (assignee deploy). 4. Move NIS-25, NIS-26, NIS-28, NIS-34, NIS-27, NIS-30 to status Deploy, assignee deploy, keeping their order. NIS-24, NIS-22, NIS-31, NIS-32, NIS-46 stay in Platform; NIS-23 has moved to UI.
Done: merged through one PR; live lane holders told; root refreshed; John told Deploy is ready to pick up.
If we do nothing: the Azure chain (Monday's demo path) queues behind Platform's local work in one session.
<!-- SECTION:DESCRIPTION:END -->
