# NIS-37 driven: V2 on an existing V1 database (Data's upd-data volume), 2026-12-06 10:58-11:04 ET

Replaces plan item 13 (an automated upgrade test), per the counsel.

## Before (main's images)
- `cis` and `payment_ops` were already at V1 + seed (from NIS-19/20/52 drives): 7 runs, 3693 quarantined rows with reason_text.
- `account` had never run on this volume, so main's account-service (root checkout, 1c12165) was started first:
  `docker compose -p upd-data -f docker-compose.yml --env-file <wt>/.env --env-file <data env, COMPOSE_PROFILES=all> up -d --build --wait postgres kafka account-service`
  -> account: `1|account schema|t`, `|seed|t`; SR-10311 = `corr-2b81d0e4-5c1a`, payload has no meterAccess.
  cis.work_item SR-10311: no meterAccess.

## After (branch images, same volume)
`docker compose -p upd-data ... up -d --build --wait postgres kafka keycloak azurite sftp mock-cis account-service payment-watcher`: all Healthy (11:02).

flyway_schema_history:
```
account:     1 account schema t | seed t | 2 api checks t (16:01:24Z) | seed t (re-applied)
cis:         1 cis schema t     | seed t | 2 api checks t (16:01:23Z) | seed t (re-applied)
payment_ops: 1 payment ops schema t | seed t | 2 api checks t (16:01:21Z)
```
- account SR-10311: correlation_id `a0d0ccba98935e6313174bb8db4a5ade`, meterAccess `{"notes": "Side gate, meter on the left", "phone": "(614) 555-0142"}`
  (the V2 md5 rewrite let the CHECK land on the old value; the seed's DO UPDATE then set SR-10311's own).
- cis.work_item SR-10311: the same meterAccess.
- quarantined_row columns: run_id, row_number, raw, account_id, amount_raw, reason_code, detail (reason_text gone); still 3693 rows.
- payment_run: started_at NOT NULL; amount_posted numeric precision 18.

## The API, with a real customer token
PKCE login as `jordan` against the stack's Keycloak (tools/dev/test_realm.py's pkce_login), then
`GET http://127.0.0.1:17310/api/service-requests/SR-10311` (account-service):
```
login: token status 200
status 200
correlationId a0d0ccba98935e6313174bb8db4a5ade
details.meterAccess {"notes": "Side gate, meter on the left", "phone": "(614) 555-0142"}
status/type CONFIRMED START
```

## A file with quarantined rows reaches a terminal status (the processor no longer writes reason_text)
`tools/dev/drop-file.sh --stack data PAY-20261130.csv` (3 rows: one good to 0000-4410-77, one BAD_AMOUNT, one unknown account):
```
ARCHIVED PAY-20261130.csv
run: NEEDS_REVIEW | rows_total 3 | posted 1 | quarantined 2 | amount_posted 12.34 | started_at set
quarantined: 2 BAD_AMOUNT, 3 ACCOUNT_NOT_FOUND
watcher log: run 9309d915-…: PAY-20261130.csv NEEDS_REVIEW rows=3 posted=1 quarantined=2 / exit=0 outcome=ARCHIVED
```
Stack brought down afterwards (volumes kept).
