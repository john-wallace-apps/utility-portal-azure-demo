# NIS-33 counsel: Architect

Card: NIS-33 (dev Service Bus Basic namespace with the email-outbound queue, for local runs). Plan at 34e8bb1, with the Investigator's report as the facts. 2026-12-05.

## My read

The plan sits where it should. `infra/`, `tools/`, `.github/` and `docker-compose.yml` are Platform paths (lanes.md:13). It follows architecture.md §4 (Basic for dev, Standard in Azure, no connection strings in Azure config), so it needs no ADR. The Azure part holds up: the module takes `sku` and `sasPolicies` as parameters, outputs names only, and NIS-25 turns off local auth and uses managed identity. The env names already have one home (.env.example:39-40 and compose:217-218), and the plan keeps them. My three points are about the seam the plan leaves out, not the module itself.

**1. The queue has a second reader that the plan does not mention.** The ratified `GET /ops/dead-letters/summary` (account-api.openapi.yaml:612) returns `emails: { count, windowHours: 24 }`. NIS-17 (Mock CIS work queue and ops read APIs) owns that endpoint. So the Mock CIS has to read the `email-outbound` dead-letter queue. That reader is in no architecture row (§2 lists Mock CIS's "Talks to" without Service Bus). The plan has no principal for it, and guard (b) says "never Manage". Three outcomes follow:
- NIS-17 reuses the Worker's `listen` string. One secret then has two holders, and the Mock CIS could receive and complete email commands, which carry customer email addresses (never-exempt 4).
- Someone adds a Manage rule later to get runtime counts.
- The tile has nothing to read on demo day.

Smallest fix in this card: make the module's policies a parameter (an array of `{name, rights}`, default `send` [Send] and `listen` [Listen]). Guard (b) stays "queue-scoped, Send or Listen only, never Manage". Record the question on NIS-17: a third Listen-only rule (for example `dlq-read`) that **peeks** `$DeadLetterQueue` and counts by time, without Manage. In Azure the equivalent is a Data Receiver role on the queue. Also add one line to architecture.md §2 (Mock CIS reads the email DLQ count). The read across the service boundary is then written down, as the `payment_ops` exception is. Size: about 5 Bicep lines and 2 doc lines. Whether Listen-peek is enough and the role names in RBAC are UNCHECKABLE here. The Operator or Security seat should confirm them.

**2. The worker's config in Azure has no name yet.** The same image must run with two connection strings locally and with namespace plus managed identity in Azure (NIS-25 AC2). The plan outputs "names only". It should also output the namespace's host name, `<name>.servicebus.windows.net`, which is not a secret, so NIS-25 can feed it to the worker. NIS-18 (the Notification Worker) and NIS-25 (Azure Bicep and azd) then pick one env name for it, for example `SERVICEBUS_NAMESPACE`. Neither card records this today. Also, NIS-25 does not say it reuses this module (Investigator claim 6). Add a note on NIS-25 so the module does not end up with a second copy in Azure.

**3. Queue properties: make the Bicep module the one home.** The grade is MINOR: two holders, nothing measured. architecture.md §3.3 holds "5 attempts". TTL PT1H and lock PT1M are written nowhere. Have the module cite §3.3 for the 5 and own the rest. The cheaper way out of the second holder is to delete the emulator profile (config.json, the two compose services, the two `SERVICEBUS_EMULATOR_*` vars, the README row). John kept it on purpose as "optional" (architecture.md §4), so that is his call, not this card's. If he keeps it, the recorded debt line is enough.

## Smaller notes for the implementer

- **Guard (d) catches itself.** The test script contains the literal `SharedAccessKey=`, and so would any README example of a connection string. Build the pattern so the script does not match itself, and use bare placeholders in .env.example.
- **CI.** Every existing `test-*.sh` runs in the required `tools` job, which runs on macos-latest. Put the guard there. A new required check means a ruleset change, which is gated. If the image has no `az`, use a pinned Bicep CLI. Do not skip quietly, because a guard that does not run is not a guard.
- **The root key still exists.** Azure creates `RootManageSharedAccessKey` on every namespace. The `env` step must list keys only for the queue rules, by name.
- **ADR-006 fallback.** The tunnel fallback now depends on the dev namespace too, so `down` waits until after Tuesday's demo. The README should say so (the tag already implies it).
- Keep region and resource-group names in the dev params file only, never as module defaults. NIS-25 picks its own.

## Frame challenge

What I tried:
- **Kafka locally for email, as ADR-002 does.** This is a local-only shortcut with no Azure counterpart for the Service Bus code path, which goes against goal one. Rejected.
- **Deploy the dev namespace through azd as an early slice of NIS-25.** It mixes two toolchains and pulls the whole of `azd up` forward. Rejected.
- **One Standard namespace for dev and Azure.** Standard costs a little per hour and still needs SAS keys locally. No gain.

The frame holds for the module. It is wrong in one place: it treats the queue as private to the Worker when the ratified ops contract gives it a second reader (point 1).

## Recommendation, ranked

1. Make policies a parameter, record the dead-letter reader on NIS-17 and in architecture.md §2 (point 1).
2. Output the namespace host name, and note on NIS-25 and NIS-18 that the module is reused and the Azure-mode env name needs picking (point 2).
3. Make the module the home of the queue properties, and offer John the deletion of the emulator profile (point 3).

Slope: flat. The card adds one module, one script and one guard. Point 1 stops a later patch (a shared key or a Manage rule) before it happens. Size stays at about 100-120 lines, on the S/M line the Investigator noted.

**What would change my mind:** NIS-17's plan computing the email count without touching Service Bus (for example from a Worker-owned table or event), or John dropping the email half of the tile. Then point 1 shrinks to "keep policies a parameter".
