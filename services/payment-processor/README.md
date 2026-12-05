# Payment Processor (NIS-19)

A **job**: it processes one bank file, then exits. The file format is docs/contracts/payment-file.md. It
posts through the Mock CIS batch API (contracts/cis-internal.openapi.yaml) and publishes one
`payment.posted.v1` per posted row through the outbox (docs/contracts/events.md).

## Run it

```bash
docker compose --profile all up -d --wait   # postgres, kafka, keycloak, mock-cis (and the rest)
docker compose --profile job run --rm -e PAYMENT_FILE=/samples/PAY-20261204.csv payment-processor
```

`local/sample-files/` is mounted at `/samples`. Each start does three things:
- drains any events an earlier run left in the outbox;
- processes `PAYMENT_FILE`, if it is set;
- drains the outbox again.

It then logs one summary line, `payment job: result=… run=… status=… rows=… posted=… quarantined=… events_published=… events_pending=… exit=…`, and exits.

## Exit codes (the seam with NIS-20's watcher and NIS-29's Azure job)

| Exit | Meaning | What to do |
|---|---|---|
| 0 | Nothing left undone. Either the run finished (POSTED, NEEDS_REVIEW or REJECTED), the file is a **duplicate run** (its name is already a finished run; nothing was read or sent), or no file was given. | Archive the file. |
| 1 | Work left undone. One of: the CIS refused or failed (the run stays **RUNNING**); events are still in the outbox; the file name is not `PAY-YYYYMMDD.csv`; the file could not be read; or a different file arrived under a RUNNING run's name. | Re-run with the **same bytes** to finish. Never archive. |

## Rules it keeps (class 3: a payment posts once; every row of a finished run has one outcome)

- **Run id.** The run id is a UUID v5 of the file name plus the SHA-256 of its bytes. A resume only ever re-reads the bytes it started on; a changed file under a RUNNING name is refused.
- **Every pass reads the whole file.**
  - The business date ("not in the future") is the run's `started_at` in America/New_York, so a resume decides stage 1 the same way.
  - Rows already quarantined in the run are final and never resent.
- **Resends after a crash.** A row posted before a crash comes back from the CIS as DUPLICATE with this run's id. It counts as POSTED once, and its event insert is `ON CONFLICT (id) DO NOTHING`.
- **Counts.** They are written once, at finish (`WHERE status = 'RUNNING'`). The `payment_run_counts` CHECK holds posted + quarantined = total.
- **CIS failures.** A 4xx from the CIS, or a 200 without exactly one result per payment sent, fails the run (exit 1, still RUNNING). It is never turned into quarantined rows. A 5xx or timeout is resent with the same body, 3 attempts in all.
- **Logs.** They carry the run id, file name, row numbers and counts only. They never carry a raw row, an account, an amount, the client secret or the token. Kafka send failures are logged by topic and exception class (a quiet ProducerListener), not by key or payload.

## Configuration (environment only; the same image locally and in Azure)

| Variable | Locally (compose) |
|---|---|
| `PAYMENT_DB_URL`, `PAYMENT_DB_USER`, `PAYMENT_DB_PASSWORD` | postgres, `payment_svc` |
| `SEED` | `true` (seeds the ops screen's run history) |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092`. In Azure: the Event Hubs Kafka endpoint, with auth from NIS-26 (pass-through `spring.kafka.properties.*`) |
| `CIS_BASE_URL`, `CIS_TOKEN_URI`, `CIS_TOKEN_SCOPE`, `CIS_CLIENT_ID`, `CIS_CLIENT_SECRET` | mock-cis; Keycloak client `payment-processor`, secret from `PAYMENT_PROCESSOR_CLIENT_SECRET` |
| `PAYMENT_FILE` | a path inside the container |
| `CIS_TIMEOUT`, `CIS_BACKOFF`, `KAFKA_SEND_TIMEOUT`, `KAFKA_*_MS` | short defaults; see `application.yml` |

Tokens come from service-security's `ServiceTokens` (client credentials, cached and renewed; one holder for every CIS caller).

## Not here

- The blob file source and archive step: NIS-20, locally and for the Azure job.
- The Logic App that starts the job: NIS-29.
- Topic creation: tests create `payments`; the stack's topic init is Platform's.
