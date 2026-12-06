# NIS-58 drive (2026-12-06 16:47 UTC / 11:47 ET, Services lane stack)

**What ran:** `tools/dev/lane-stack.sh up services` (postgres, kafka with NIS-62's kafka-init topics, keycloak). account-service and mock-cis were built from this branch (`docker compose -p upd-services … up -d --build account-service mock-cis`). payment-processor ran once with no file (`--profile job run --rm --build payment-processor`).

**Which component answered, and what it showed:**
- **account-service and mock-cis** both reached `healthy` with `logServerErrorDetail: false` in their datasource properties. An unknown driver property would have failed the datasource at startup.
- **payment-processor** started with the property, applied payment_ops' 3 migrations to v2, logged `payment job: result=NO_FILE`, and exited 0.
- **mock-cis** got a requested event whose requestId is `SR-12`, outside `^SR-[0-9]{5,}$`, produced with `kafka-console-producer.sh`. It refused all three attempts before any lookup: account-service's log has 0 lines for `service-requests/SR-12`. The log line reads per attempt:
  `requests: attempt refused (<event id>: requestId does not match the contract's pattern); the record is dead-lettered once 3 attempts fail`
  The DLT record's header: `kafka_dlt-exception-cause-fqcn:com.demoutility.cis.requests.Refused`.

**Not driven:** a constraint failure inside a running container. The guard is proven by the DriverDetailTest and PaymentProcessorApplicationTest marker tests through each app's own datasource (guard-proofs.md).
