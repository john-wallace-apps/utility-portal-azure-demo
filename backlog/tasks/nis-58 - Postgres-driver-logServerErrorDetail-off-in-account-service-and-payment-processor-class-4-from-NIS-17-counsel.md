---
id: NIS-58
title: >-
  Postgres driver: logServerErrorDetail off in account-service and
  payment-processor (class 4, from NIS-17 counsel)
status: Services
assignee:
  - '@services'
created_date: '2026-12-06 05:28'
updated_date: '2026-12-06 05:28'
labels:
  - mon
dependencies: []
priority: high
ordinal: 37000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services (account-service); payment-processor is the Data lane's module, so its line needs Data's word on this card. Never-exempt class 4, from NIS-17's counsel (Risk F1), carded at high on John's word, 2026-12-06 ("2. yes").

The Postgres JDBC driver (42.7.x, logServerErrorDetail on by default) puts the server's Detail, e.g. "Failing row contains (...)", in the SQLException message. On a constraint failure that row can hold customer data (account.service_request.payload holds addresses and a phone number), and the message reaches logs and the dead-letter topic's headers. NIS-17 sets spring.datasource.hikari.data-source-properties.logServerErrorDetail=false for the Mock CIS and drops the exception headers from DLT records in services/messaging DeadLetters (every consumer). This card does the datasource property for account-service and payment-processor, each proven with a marker in a log-safety test, deleting the line to watch it fail.
If we do nothing: a constraint failure in account-service or payment-processor can quote a customer's row into a log.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 account-service and payment-processor datasources set logServerErrorDetail=false
- [ ] #2 A test forces a constraint failure with a marker value and asserts the marker is in no log line; deleting the property makes it fail
<!-- AC:END -->
