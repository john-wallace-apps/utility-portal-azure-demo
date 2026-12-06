---
id: NIS-45
title: >-
  lanes.md: add services/service-security/ and services/test-support/ to the
  Services row
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 21:08'
updated_date: '2026-12-06 02:28'
labels:
  - sat
dependencies: []
priority: medium
ordinal: 26000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform (docs/process/** is Platform's). Rule-file change: counsel per docs/process/counsel.md (rules mode); size S.
Promised to Services by NIS-21's holder (2026-12-05). NIS-16 (merged, PR #13) added two Maven modules: services/service-security/ (shared JWT validation: audience AND role, problem+json 401/403) and services/test-support/ (Testcontainers DB bootstrap, test JWKS server, OpenAPI response oracle). Until this lands Services treats them as theirs under the services/pom.xml shared-file rule.
Done: both paths in the Services row of docs/process/lanes.md; live lane holders told (CLAUDE.md "Rules change while you run"); root refreshed.
If we do nothing: two shared modules have no listed owner; another lane could edit them without Services' agreement.
<!-- SECTION:DESCRIPTION:END -->
