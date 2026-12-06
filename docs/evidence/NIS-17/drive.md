# NIS-17 drive: the real chain (2026-12-06 01:06 ET, Services lane stack)

**What ran:** the Services lane stack (`tools/dev/lane-stack.sh up services`: postgres, kafka, and keycloak with NIS-21's realm). On top of it, `account-service` and `mock-cis` were built from this branch (`docker compose -p upd-services … up -d --build account-service mock-cis`). The six topics were created by hand with `kafka-topics.sh` (compose creates none; that's Platform's). jordan and ops signed in through the portal client's authorization-code + PKCE login (`tools/dev/test_realm.py`); the script is the one in the card's notes. It prints no token or secret.

**Which component answered:** the Account Service container took the submit and served the customer's status. It published `service-request.requested.v1` to the lane Kafka. The Mock CIS container consumed it in consumer group `mock-cis`, fetched the details from the Account Service's `/internal` with the mock-cis client's token, and queued the work item. Ops calls went to the Mock CIS on :17211, which published the result through its outbox. The Account Service's results consumer moved the request. No component was stubbed.

**Not driven here:**
- The portal screens: the Services stack has no gateway. The move video is NIS-23 (UI).
- The payment-run list, with data: this stack never ran the Payment Processor (a Data-lane job), so `payment_ops` does not exist here and `GET /api/ops/payment-runs` answered 500 (`BadSqlGrammarException`, class only in the log). PaymentRunsTest covers it against the processor's real V1 migration and grant.

## Output
```
tokens: jordan (customer, 0000-1234-56), ops (ops-admin)

## Confirm by the clerk
jordan POST /api/service-requests: 202
jordan status SR-10484: SENT_TO_BILLING
ops GET /api/ops/work-queue: SR-10484 PENDING type=MOVE details.stop.address present=True traceparent served=False
ops POST confirm: 200 {"status": "CONFIRMED", "decidedBy": "CLERK", "cisOrderNumber": "CIS-810484"}
ops POST confirm again: 409 {"type":"https://demoutility.example/problems/already-decided","title":"Already handled","status":409,"detail":"This request was already confirmed or rejected.","instance":"/api/ops/work-queue/SR-10484/confirm"}
jordan GET SR-10484: 200 status=CONFIRMED timeline=[('SUBMITTED', True), ('CHECKED', True), ('SENT_TO_BILLING', True), ('CONFIRMED', True)]

## Reject by the clerk (clerk text stays in the CIS)
jordan POST /api/service-requests: 202
ops POST reject: 200 rejection={"reasonCode": "DATE_UNAVAILABLE", "reasonText": "Crew booked that week (clerk note)", "at": "2026-12-06T06:07:05.327963Z"}
ops POST confirm after reject: 409
jordan GET SR-10485: status=REJECTED rejection={"reasonCode": "DATE_UNAVAILABLE", "reasonText": "We can't schedule service on that date. Please choose another date.", "at": "2026-12-06T06:07:05.327963Z"}

## Auto-confirm
ops PUT /api/ops/settings: 200 {"autoConfirm":true,"autoConfirmDelaySeconds":3}
jordan POST /api/service-requests: 202
jordan SR-10486: CONFIRMED after 4.1s
decidedBy: AUTO
ops PUT settings back: 200 {"autoConfirm":false,"autoConfirmDelaySeconds":10}

## The gate
jordan (customer) GET /api/ops/work-queue: 403
ops GET /api/ops/payment-runs: 500 ({"type":"about:blank","title":"Internal Server Error","status":500,"detail":"Internal error; safe to retry.","instance":"/api/ops/payment-runs"} runs)
ops GET /api/ops/payment-runs/not-a-uuid/quarantine: 404
```

## Checks on the containers
- The consumer group the Mock CIS joined, from its log: `groupId=mock-cis`.
- Customer data in the Mock CIS log (`42 Elm`, `Lakeview`, the clerk's note): 0 lines.

## Round 1 re-drive: a dead letter names its cause (2026-12-06 01:25 ET, at 87b716f)
An event for an unknown request (SR-99999901) was produced with `kafka-console-producer.sh`. Account-service answered its own not-found, the Mock CIS made 3 attempts and dead-lettered the event. The record's exception headers, read with `kafka-console-consumer.sh --formatter-property print.headers=true`:
```
kafka_dlt-exception-fqcn:org.springframework.kafka.listener.ListenerExecutionFailedException
kafka_dlt-exception-cause-fqcn:com.demoutility.cis.requests.Refused
```
No message or stack-trace header. The Mock CIS log: `requests: refused, dead-lettered after 3 attempts: SR-99999901: unknown to the Account Service` (one line per attempt, ids only).
