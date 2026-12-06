---
id: NIS-56
title: >-
  BusinessZone: move the other America/New_York copies to the contracts-java
  constant (NIS-14 counsel)
status: Services
assignee:
  - services
created_date: '2026-12-06 04:13'
updated_date: '2026-12-06 04:14'
labels: []
dependencies:
  - NIS-14
priority: low
ordinal: 35000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services (seam: touches Data's and UI's files with their agreement). Risk flag: unflagged. Counsel: no (S).

From NIS-14's counsel (the Architect graded it MAJOR): the business time zone America/New_York is a constant in two payment-processor classes, two mock-cis classes, the cis schema SQL and the portal's display.ts. NIS-14 added the one home, com.demoutility.contracts.BusinessZone (contracts-java). Move the Java copies to it. The SQL and the portal cannot import Java, so give each a comment pointing at BusinessZone, plus a test that they agree, as OneHomeTest does.
If we do nothing: the next change to the zone (or a second zone) misses copies silently.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No Java copy of America/New_York outside BusinessZone
- [ ] #2 A test fails if the SQL or portal copy differs from BusinessZone
<!-- AC:END -->
