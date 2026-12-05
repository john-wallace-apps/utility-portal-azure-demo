# ADR-008: Thin events; consumers fetch customer details by reference

**Status:** Accepted (John, 2026-12-05, NIS-5)

## Context

The draft `service-request.requested.v1` carried the new address, the final-bill address, a phone
number and free-text meter notes. Never-exempt class 4 forbids customer data in events: once
published, it sits in Event Hubs retention, in dead-letter topics and in every consumer's error logs,
and cannot be recalled. The Mock CIS still needs the details: NIS-4's ratified `WorkItem.details`
shows them to the ops clerk.

## Decision

Events carry ids, types, dates, flags and money, never a customer's name, email, phone, address or
typed text. When a consumer needs the details, it fetches them by reference over an internal API
(the claim-check pattern). For service requests, the Mock CIS calls the Account Service's
`GET /internal/service-requests/{requestId}` (`contracts/account-internal.openapi.yaml`) when it
consumes the event, checks the returned account id against the event's, and stores the details in
its work item. Rejection reasons are canned text per reason code, not clerk free text.

Enforced by `contracts-java`'s `PrivacyAllowlistTest`: every event property is on a checked-in
allowlist, and every object schema is closed.

## Consequences

- Customer details leave the event stream, its retention, the dead-letter topics and consumer logs.
  They remain in their home row (`account.service_request.payload`) and the CIS's working copy
  (`cis.work_item.payload`), both scoped by account and never logged.
- A new synchronous edge, Mock CIS → Account Service, with its own audience (`account-internal`)
  held by the Mock CIS alone (architecture.md §5). A lookup failure is retried with backoff (1 s,
  10 s, 60 s) outside the three poison attempts, so a restarting Account Service never dead-letters
  a good request; a 404 or account mismatch goes to the dead-letter topic.
- One HTTP call per service request at the CIS: negligible at demo scale and at the design target
  (15,000 requests a day).
- Rejected alternatives: addresses in the event with a written exception (rejected by John);
  encrypted fields (key management for a demo); the Account Service pushing details over the CIS
  internal API (changes NIS-4's ratified contract, and a dual write).
