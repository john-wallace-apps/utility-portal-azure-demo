# NIS-17 counsel: Operator (plan v1, board commit 4a8ddd2)

Read 2026-12-06, worktree `wt/NIS-17` (f5804c4), using the Investigator's corrections. Read-only.

## Read

The code plan is sound for running in production: offsets commit after the transaction, the outbox
survives a restart, and decide-once plus `FOR UPDATE SKIP LOCKED` (auto-confirm and `OutboxRelay.batch`)
make two replicas safe. A redeploy loses nothing in flight: an uncommitted offset is delivered again and
de-duplicated by `processed_event`, and a half-done decision rolls back. My concerns are the failures
that look fine in Azure, and one hosting fact the plan does not mention.

1. **Scale to zero stops the whole card (hosting, not code).** ADR-001:15 picks scale-to-zero. This
   card makes the Mock CIS a Kafka consumer and adds two `@Scheduled` loops. Under HTTP scaling, an idle
   replica count of 0 means no consumption and no auto-confirm, and nothing reports an error. The demo
   reads as "CIS is slow". The fix belongs to Deploy (NIS-25): `minReplicas: 1` for mock-cis, at least
   during the demo window. Cost (my estimate, not measured): one 0.5 vCPU / 1 GiB replica billed at the
   idle rate for a few days is well under a dollar, but kept on all month it uses up much of the free
   grant. A 1 s poll may also keep the replica on the active rate rather than the idle rate (unverified).
   Recommend `AUTO_CONFIRM_POLL_MS` around 5000 in Azure; it is env-only, so no code change.
2. **"Retry forever" needs a signal.** Three causes retry at 60 s and are never dead-lettered: 5xx,
   401/403, and connection refused. 401 is the likeliest Azure failure: a managed identity or app role
   that is not yet granted (NIS-26 is still in Deploy). The result is a stalled partition that looks
   like a quiet one. Smallest fix: one WARN line per retry, with the request id, the HTTP status or
   exception class, and the attempt count, never the body. The evidence check after deploy is then: no
   such WARN in the mock-cis revision's logs, and consumer group `mock-cis` lag on `service-requests`
   back to 0.
3. **Two failures the plan routes the wrong way:**
   - **A wrong `ACCOUNT_SERVICE_INTERNAL_URL` returns 404.** In Container Apps, an unknown or stopped
     app on the internal FQDN gets an envoy 404 (HTML), so the first real requests would go silently to
     `service-requests.dlt`. The contract's 404 is `application/problem+json`
     (`contracts/account-internal.openapi.yaml:54`). Treat only a problem+json 404 as `Refused`; treat
     any other 404 as `LookupUnavailable`. About 5 lines and one test.
   - **Token-endpoint failures** (a Keycloak or Entra timeout, `invalid_client`) arrive as Spring's
     OAuth2 client exceptions, not as an HTTP status. They must map to `LookupUnavailable`. Otherwise
     they take the 3-attempt path into the DLT, or fall in Spring Kafka's default fatal list. Add a test
     with the token stub down. Also state in the code that the transient type is never on the fatal list.
   - On 403 (Investigator claim 6): Spring evicts the cached token only on 401, so retrying a 403 just
   repeats it. Keeping 403 transient is still right (better than eating requests into the DLT), but the
   javadoc and the plan should drop "because the token is dropped" as the reason.
4. **Shared resources.** One Postgres server: two pollers at 1 s each is trivial load. If Postgres is
   stopped (architecture.md:95, "stopped when idle"), the pollers log a warning every second; the relay
   already logs once per drain. That is acceptable, but say so on the card. The 60 s sleep stays under
   the 300 s `max.poll.interval`, and spring-kafka's sleep can be interrupted, so a revision swap is not
   held up for 60 s. Event Hubs' own poll limits could not be checked offline (Investigator claim 10).
   Deploy checks them.
5. **Cost of option (b):** the Service Bus peek needs a Listen rule on the existing dev namespace
   (Basic). That costs nothing extra, but it is a cross-lane wait. **I back option (a)**, splitting the
   dead-letter summary off: nothing billed, and no Deploy dependency mid-card.

## Smallest right version

The plan as written, plus about 30 lines:

- the retry WARN line (item 2);
- the problem+json check on 404 (item 3);
- OAuth2 client exceptions mapped to transient, with a test (item 3);
- a line on the card asking Deploy (NIS-25) for `minReplicas: 1` on mock-cis and an
  `AUTO_CONFIRM_POLL_MS` value in Azure.

Same image: yes, provided `ACCOUNT_INTERNAL_CLIENT_SECRET` may be blank in the Azure managed-identity
mode (NIS-26's switch). Investigator claim 7 says the secret is required today. Confirm before NIS-25
wires it.

## Slope

Flat. Two schedulers that copy a known shape, and an additive overload in `DeadLetters`. No new
resource and nothing billed.

## Recommendation (ranked)

1. Map token-endpoint failures and non-problem+json 404s to transient. Without this, a misconfiguration
   in Azure dead-letters real requests silently.
2. Add the per-retry WARN line, and name "consumer group lag back to 0, no WARN in the revision's logs"
   as this card's evidence after the Azure deploy.
3. Hand Deploy the `minReplicas: 1` ask for mock-cis (and its poll interval) on NIS-25.

## What would change my mind

- If Deploy uses a KEDA Kafka scaler for mock-cis, item 1 becomes "scale on lag", and the demo then
  pays a cold start of a few seconds on the first confirm.
- If account-service's internal ingress never returns non-problem 404s in practice, item 3's first fix
  is noise. That needs one live probe after NIS-25.
