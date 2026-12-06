---
id: NIS-17
title: >-
  Mock CIS: work-queue consumer, confirm and reject, auto-confirm, results
  publisher, ops read APIs
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-06 05:10'
labels:
  - sun
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
  - NIS-14
priority: medium
ordinal: 6000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

ADR-007. Consume `service-request.requested.v1` into `cis.work_item` (idempotent). Ops endpoints to list, confirm and reject (role ops-admin); each decision publishes the result through an outbox. Auto-confirm scheduler with the configured delay. Ops settings, payment-runs and quarantine read endpoints (reading payment_ops), dead-letter summary.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A non-ops-admin token gets 403 on every ops endpoint (test, guard proven by deletion)
- [ ] #2 Confirm or reject publishes exactly one result event, even on retry
- [ ] #3 Auto-confirm confirms after the delay when on, and never when off
- [ ] #4 Duplicate requested-event delivery creates one work item
- [ ] #5 On consuming service-request.requested.v1, fetches the details from GET /internal/service-requests/{id} (ACCOUNT_SERVICE_INTERNAL_URL, internal ingress, never APIM); 5xx or timeout retried with backoff 1s/10s/60s outside the 3 poison attempts; 404 or an accountId mismatch → service-requests.dlt; never logs the response (NIS-5)
- [ ] #6 Rejected events carry the canned reasonText for each reasonCode from contracts-java (John, 2026-12-05: no clerk free text in events); every consumer uses EventGuards.requireAccountMatch (NIS-5)
- [ ] #7 Decide once: confirm/reject/auto-confirm is a conditional update from PENDING; the loser of a race publishes nothing. A lookup that keeps failing (5xx) keeps retrying at 60 s and is never dead-lettered (NIS-5 review)
- [ ] #8 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5)
- [ ] #9 The reject path stores the clerk's reasonText in cis.work_item for ops only and NEVER passes it into service-request.rejected.v1: build the event with ServiceRequestRejected.of(code) (NIS-5 review R2-F3)
- [ ] #10 A non-uuid runId in /api/ops/payment-runs/{runId}/quarantine is 404, never 500 (moved from NIS-16 AC #8: the only run-id path is NIS-17's)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): AC #10 moved here from NIS-16 (its plan; the run-id path is an ops endpoint). From NIS-16's counsel: Mock CIS /api/** is already gated in NIS-16 as aud account-api AND role ops-admin (fail closed); NIS-17 adds the routes under it. Reuse services/service-security and services/test-support (NIS-16). The lookup is proven by test only until NIS-14 merges (outgoing holder's caution).

2026-12-05 16:28 ET, seam note from NIS-33 (dev Service Bus namespace; Platform, nisource-interview-6a). For /ops/dead-letters/summary emails.count: the email-outbound queue has queue-scoped SAS rules send and listen (the Notification Worker's), and its guard forbids Manage rights and the namespace root key. Reading the count through the admin API needs Manage, so count by PEEKING the $DeadLetterQueue sub-queue (peek-only, never receive) with your OWN Listen rule. Adding it is one entry in infra/dev-servicebus.bicep's queueRules (and the same in NIS-25): ask Platform. Never borrow the Worker's listen string: it can consume live email commands, which carry email addresses.

2026-12-05 21:32 ET (Services, nisource-interview-4c), from NIS-14's counsel: (1) depends on NIS-14 (the /internal lookup; the dependency is added); (2) de-duplicate service-request.requested.v1 on its event id, because the relay can re-send it, and a second pass could produce a conflicting decision (NIS-14 also guards: a decided request stays decided); (3) reuse services/messaging (dead-letter handler with Topics.deadLetter, quiet producer listener, tolerant reader, outbox relay) from NIS-14, never a copy.

2026-12-05 22:06 ET (Services, nisource-interview-4c): correction to the 16:28 seam note from NIS-33. infra/ now belongs to the Deploy lane (NIS-51), so the DLQ peek-only Listen rule in infra/dev-servicebus.bicep's queueRules (and NIS-25) is asked of DEPLOY, not Platform.
<!-- SECTION:NOTES:END -->
