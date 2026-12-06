# NIS-60 counsel: Risk steward (plan mode)

Plan read at dfb30c4, together with the Investigator's report. Checked 2026-12-06 in the NIS-60 worktree: `OutboxRelay.java:84-89` waits for the broker's ack before it marks a row sent. account-service, mock-cis and payment-processor all keep `processed_event`. kafka-clients 3.9.2 ships `BasicOAuthBearerToken` only under `internals.secured`. On NIS-25's branch, `apps.bicep` gives each app one user-assigned identity.

## My read

This card cannot do much irreversible harm. No key exists (`disableLocalAuth: true`), so none can leak. Per-hub rights live in Bicep (NIS-25, a flagged `infra/**` path), not here. The plan adds no namespace-wide grant. I walked four ways it could go wrong:

- **The token expires, or IMDS fails, mid-run.** Producer sends fail, and the relay keeps the row because it never got an ack. Consumers stop polling and commit nothing. Events are delayed, never lost (class 3 holds).
- **Event Hubs rejects `enable.idempotence`.** The first produce fails loudly and no row is lost. If NIS-30 then turns idempotence off by env to make Monday noon, producer retries can duplicate events. Consumers already de-duplicate on the event id through `processed_event`. So deferring this, as the plan does, is safe. Turning idempotence off is a safe fallback too, and needs no extra ceremony.
- **mock-cis has no `KAFKA_BOOTSTRAP_SERVERS` (Investigator #11).** The app fails at start (closed), so this is not never-exempt. It is Deploy's line to add.
- **Someone falls back to a SAS key under deadline pressure.** The server refuses it (`disableLocalAuth`), and `test-arm.sh` rejects `SharedAccessKey`. The hole cannot be reopened without changing Bicep.

**The host check** (`*.servicebus.windows.net`) is cheap and worth keeping. Do not count it as the authorization guard, though. Anyone can create a namespace under `servicebus.windows.net`, and Event Hubs tokens are honoured by role, not by namespace. The real guards are the per-hub roles and the integrity of the Bicep env. Match on a leading dot and ignore case: `host.toLowerCase(Locale.ROOT).endsWith(".servicebus.windows.net")`.

## Never-exempt findings (concrete mechanisms; small fixes for this card)

1. **A token in `toString` (class 1).** If the implementer writes the `OAuthBearerToken` as a Java record or a Lombok `@Data`, the generated `toString()` prints the token. Any log line or assertion failure that formats the token then writes a live bearer token to logs, and to CI output. Fix: a plain final class whose `toString()` leaves out the value. Add one unit test that `toString()` does not contain the fake token string. Prove it by deletion, like the other guards.
2. **`principalName()` (class 1 and 4 adjacent; Investigator #15).** Kafka logs the principal name at INFO on every refresh (`ExpiringCredentialRefreshingLogin`). Microsoft's sample decodes the JWT to fill it. On the laptop probe, that writes John's UPN (his email) into logs. Fix: set it to the `AZURE_CLIENT_ID` value (an id), or a constant. Never decode the JWT.
3. **The laptop probe (class 1, and an event into a live hub).** Two ways this goes wrong:
   - A probe run at DEBUG, with its output pasted into `docs/evidence/NIS-60/` or onto the card, can put a JWT into git history. A token in history cannot be taken back.
   - If John's az identity turns out to hold a data role, a probe *produce* writes a junk event into a real hub. mock-cis or a later consumer then acts on it.

   Fix: probe read-only, with an AdminClient `describeCluster` or `listTopics`, never a produce. A successful SASL handshake proves the token path. Keep logs at INFO. Before committing any evidence, run `grep -c eyJ` over it and get 0.

The slice test must check config maps only. It must never call `createProducer()`, which would build the real `DefaultAzureCredential` and, on John's Mac, use his az CLI sign-in.

## Ceremony to drop

The "Run forest.py" step: the tool is not wired into this repo (Investigator). Drop the step and say so in the counsel note; do not install the tool for this card. Everything else in the test list is proportionate for a flagged path.

## Smallest right version, size, slope

The plan as written, plus the three fixes above: about 15 more lines (a `toString`, a principal-name rule, one test) and one sentence in the plan for the probe. It stays M. Slope: healthy. Auth lives once in messaging, in the library the project already ships, and nothing is copied per service.

## Recommendation

Go, with findings 1 to 3 written into the plan's Tests and NOT DOING sections. All three are small, so: fix here.

## What would change my mind

If NIS-25's Bicep gave any app a namespace-scope role or a shared identity, the class 2 question would move to NIS-25 and become a blocker there, not here. If Microsoft's docs show Event Hubs tokens are bound to a namespace audience, the host check becomes a real guard, and its deletion test matters more.
