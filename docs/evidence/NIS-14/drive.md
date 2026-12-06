# NIS-14 drive: the real chain (2026-12-05 22:40 ET, Services lane stack)

**What ran:** the Services lane stack, wiped first (`lane-stack.sh down services --wipe`, then `up`). It has
postgres, kafka, and keycloak with NIS-21's realm. On top of it, `mock-cis` and `account-service` were built
from this branch (`docker compose -p upd-services … up -d --build --no-deps`). Compose creates no Kafka
topics yet (Platform's), so the six topics were created by hand with `kafka-topics.sh` (3 partitions each).
jordan and ops signed in through the portal client's authorization-code + PKCE login
(`tools/dev/test_realm.py`). The Mock CIS token is the `mock-cis` client's client-credentials token. The
Account Service was called on :17210 (this stack has no gateway).

**Which component answered:** the Account Service container (`Started AccountServiceApplication`). It
called the Mock CIS container for the service addresses and the address check, and published to and
consumed from the lane Kafka. The results and payment events were produced with
`kafka-console-producer.sh`, shaped as NIS-17's Mock CIS and NIS-19's processor publish them. No token or
secret appears in this file.

**Not driven here:** the portal screens. The Services stack has no gateway; the end-to-end move video is
NIS-23 (UI).

## Output
```
tokens: jordan (customer, 0000-1234-56), ops (ops-admin), mock-cis client (account.internal)

## /api/me
jordan GET /api/me: 200
    {"name":"Jordan Rivera","givenName":"Jordan","email":"j.rivera@example.com","accountId":"0000-1234-56","roles":["customer"]}
ops GET /api/me: 200
    {"name":"Avery Patel","givenName":"Avery","email":"a.patel@example.com","accountId":null,"roles":["ops-admin"]}
mock-cis token GET /api/me: 403
    {"type":"about:blank","title":"Forbidden","status":403,"detail":"This token may not call this endpoint."}

## Seeded Overview and SR-10311 (SEED=true)
jordan GET /api/account/activity: 200
    [{"kind":"PAYMENT","paymentId":"BANK-20261202-000117","amount":"96.20","fileName":"PAY-20261202.csv","occurredAt":"2026-12-02T07:06:41Z"},{"kind":"BILL","statementId":"ST-0000-1234-56-2026-11","amount":"128.47","statementMonth":"2026-11","occurredAt":"2026-11-28T11:00:00Z"},{"kind":"REQUEST","requestId":"SR-10311","requestType":"START","status":"CONFIRMED","occurredAt":"2026-11-15T14:12:30Z"}]
jordan GET /api/service-requests/SR-10311: 200
    {"id":"SR-10311","type":"START","status":"CONFIRMED","correlationId":"corr-2b81d0e4-5c1a","submittedAt":"2026-11-15T14:02:10Z","timeline":[{"step":"SUBMITTED","at":"2026-11-15T14:02:10Z"},{"step":"CHECKED","at":"2026-11-15T14:02:11Z"},{"step":"SENT_TO_BILLING","at":"2026-11-15T14:02:31Z"},{"step":"CONFIRMED","at":"2026-11-15T14:12:30Z"}],"rejection":null,"details":{"type":"START","start":{"date":"

## The move
jordan POST move: 202
    {"id":"SR-10482","type":"MOVE","status":"CHECKED","correlationId":"c726efe860300103846eaa37c29fd4fb","submittedAt":"2026-12-06T03:41:21.314Z","timeline":[{"step":"SUBMITTED","at":"2026-12-06T03:41:21.314Z"},{"step":"CHECKED","at":"2026-12-06T03:41:21.314Z"},{"step":"SENT_TO_BILLING","at":null},{"step":"CONFIRMED","at":null}],"rejection":null,"details":{"stop":{"date":"2026-12-19","address":{"city":"Columbus","line1":"42 Elm Street","state":"OH","postalCode":"43215"},"serviceAddressId":"SA-0001"}
SENT_TO_BILLING after 4.36s
jordan POST same key, same body: 202
    {"id":"SR-10482","type":"MOVE","status":"SENT_TO_BILLING","correlationId":"c726efe860300103846eaa37c29fd4fb","submittedA
jordan POST same key, changed body: 409
    {"type":"https://demoutility.example/problems/idempotency-conflict","title":"Idempotency key reused","status":409,"detail":"This request was already submitted with different details.","instance":"/api/service-requests"}
jordan POST foreign/unknown service address: 422
    {"type":"https://demoutility.example/problems/validation","title":"Validation failed","status":422,"detail":"Some fields need attention.","instance":"/api/service-requests","errors":[{"message":"Choose one of your service addresses.","pointer":"/stop/serviceAd
jordan POST unserviceable start address: 422
    {"type":"https://demoutility.example/problems/validation","title":"Validation failed","status":422,"detail":"Some fields need attention.","instance":"/api/service-requests","errors":[{"message":"We don't provide gas service at that address.","pointer":"/start/

## The event on the wire (service-requests)
    0000-1234-56	{"id": "9b4d9968-1864-41b0-a438-1817bff46ef4", "data": {"stop": {"date": "2026-12-19", "serviceAddressId": "SA-0001"}, "type": "MOVE", "start": {"date": "2026-12-19"}, "accountId": "0000-1234-56", "requestId": "SR-10482", "notifyEmail": true, "submittedAt": "2026-12-06T03:41:21.314Z", "hasMeterAccess": false}, "time": "2026-12-06T03:41:21.314Z", "type": "com.demoutility.service-request.requested.v1", "source": "/account-service", "subject": "SR-10482", "accountid": "0000-1234-56", "specversion": "1.0", "traceparent": "00-c726efe860300103846eaa37c29fd4fb-9b4d9968186441b0-01", "datacontenttype": "application/json"}

## The Mock CIS lookup (/internal)
mock-cis GET /internal/service-requests/SR-10482: 200
    {"requestId":"SR-10482","accountId":"0000-1234-56","details":{"stop":{"date":"2026-12-19","address":{"city":"Columbus","line1":"42 Elm Street","state":"OH","postalCode":"43215"},"serviceAddressId":"SA-0001"},"type":"MOVE","start":{"date":"2026-12-19","address":{"city":"New Albany","line1":"118 Lakeview Drive","state":"OH","postalCode":"43054"}},"notifyEmail":true}}
jordan GET /internal/...: 403
    {"type":"about:blank","title":"Forbidden","status":403,"detail":"This token may not call this endpoint."}
ops GET /internal/...: 403
    {"type":"about:blank","title":"Forbidden","status":403,"detail":"This token may not call this endpoint."}

## A confirmation through Kafka (as the Mock CIS will publish it, NIS-17)
CONFIRMED after 7.35s
jordan GET the request: 200
    {"id":"SR-10482","type":"MOVE","status":"CONFIRMED","correlationId":"c726efe860300103846eaa37c29fd4fb","submittedAt":"2026-12-06T03:41:21.314Z","timeline":[{"step":"SUBMITTED","at":"2026-12-06T03:41:21.314Z"},{"step":"CHECKED","at":"2026-12-06T03:41:21.314Z"},{"step":"SENT_TO_BILLING","at":"2026-12-06T03:41:22.277974Z"},{"step":"CONFIRMED","at":"2026-12-06T03:42:30Z"}],"rejection":null,"details":{"stop":{"date":"2026-12-19","address":{"city":"Columbus","line1":"42 Elm Street","state":"OH","postalCode":"43215"},"serviceAddressId":"SA-0001"},"type":"MOVE","start":{"date":"2026-12-19","address":{"city":"New Albany","line1":"118 Lakeview Drive","state":"OH","postalCode":"43054"}},"notifyEmail":t

## A rejection of a second move
REJECTED after 4.11s
jordan GET the rejected request (rejection): 200
    {"reasonCode": "DATE_UNAVAILABLE", "reasonText": "We can't schedule service on that date. Please choose another date.", "at": "2026-12-06T03:42:30Z"}

## A payment through Kafka
jordan GET /api/account/activity: 200
    [{"kind":"PAYMENT","paymentId":"BANK-20261206-000201","amount":"55.00","fileName":"PAY-20261206.csv","occurredAt":"2026-12-06T03:42:30Z"},{"kind":"REQUEST","requestId":"SR-10483","requestType":"MOVE","status":"REJECTED","occurredAt":"2026-12-06T03:42:30Z"},{"kind":"REQUEST","requestId":"SR-10482","requestType":"MOVE","status":"CONFIRMED","occurredAt":"2026-12-06T03:42:30Z"},{"kind":"PAYMENT","paymentId":"BANK-20261202-000117","amount":"96.20","fileName":"PAY-20261202.csv","occurredAt":"2026-12-02T07:06:41Z"},{"kind":"BILL","statementId":"ST-0000-1234-56-2026-11","amount":"128.47","statementMonth":"2026-11","occurredAt":"2026-11-28T11:00:00Z"}]
```

The 4.36 s above is the polling loop's wall time. The step's own timestamps show the relay published
0.96 s after the submit (03:41:21.314 to 03:41:22.278; OUTBOX_POLL_MS 500). The confirmation was
produced twice, and processed_event holds it once.

## Found driving: the consumer group was named after the listener id

The first run's log showed `groupId=account-service.service-request-results` and
`groupId=account-service.payments`, because Spring uses a `@KafkaListener` id as the group by default.
events.md names groups after the consuming service. Fixed: `idIsGroup = false`, so both listeners join
`account-service` (spring.kafka.consumer.group-id). The new test `bothListenersJoinTheServicesGroup`
fails with the old annotation planted.

After the fix and a restart, the new group read both topics from the beginning. That replayed every
event of the run, including the doubled confirmation. Nothing changed:

```
GROUP            TOPIC                    PARTITION  CURRENT-OFFSET  LOG-END-OFFSET  LAG
account-service  service-request-results  2          3               3               0
account-service  payments                 2          1               1               0
SR-10311 CONFIRMED
SR-10482 CONFIRMED
SR-10483 REJECTED
processed 3
steps 8
```

## Logs
`docker logs upd-services-account-service-1 | grep -c -E "Lakeview|New Albany|Elm Street|Jordan|Rivera|j\.rivera|Avery|43054"` → `0`.

## Known, not this card's
- SR-10311's `correlationId` `corr-2b81d0e4-5c1a` breaks the contract's 32-hex pattern. Its payload
  lacks `meterAccess`. Both are NIS-37's seed fixes (Data; counsel split, settled by lanes.md).
