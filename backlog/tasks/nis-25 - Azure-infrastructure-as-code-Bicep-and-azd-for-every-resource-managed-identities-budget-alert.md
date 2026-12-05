---
id: NIS-25
title: >-
  Azure infrastructure as code: Bicep and azd for every resource, managed
  identities, budget alert
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:59Z'
labels:
  - mon
dependencies:
  - NIS-2
priority: medium
ordinal: 8000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-26, NIS-27, NIS-28, NIS-29.
Lane: Platform. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Gated: creating resources needs John's word. One `azd up` builds: resource group, Log Analytics + Application Insights, ACR, Container Apps environment with the three services and the processor job, Static Web Apps, PostgreSQL Flexible (Burstable), Event Hubs Standard with the three hubs, Service Bus Standard with `email-outbound`, Storage with the payment containers, Key Vault, user-assigned managed identities with least-privilege role assignments, and a budget alert. `azd down` removes it all.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 azd up from a clean subscription succeeds; azd down removes everything
- [ ] #2 No connection string or secret in Container Apps settings; services authenticate with managed identity where the SDK supports it, else Key Vault references
- [ ] #3 Role assignments are least-privilege (reviewed by the security seat)
- [ ] #4 Budget alert configured
- [ ] #5 Counsel (Operator and Compliance and security) convened
<!-- AC:END -->
