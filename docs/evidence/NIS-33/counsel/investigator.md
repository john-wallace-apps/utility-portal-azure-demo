# NIS-33 counsel: Investigator

Material: NIS-33's plan at 34e8bb1 (the dev Service Bus Basic namespace with the email-outbound queue). Checked 2026-12-05 against
worktree `wt/NIS-33` (main 0c37d09; origin/main 34e8bb1 differs only by board commits). There was no web access, so every
Azure fact is UNCHECKABLE here. The `az` CLI is not installed, so nothing was run against the subscription.

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | The emulator config has maxDeliveryCount 5, DLQ on expiry, lockDuration PT1M, TTL PT1H | CONFIRMED | `local/servicebus-emulator/config.json`: `MaxDeliveryCount 5`, `DeadLetteringOnMessageExpiration true`, `LockDuration PT1M`, `DefaultMessageTimeToLive PT1H`, `RequiresSession false` |
| 2 | `SERVICEBUS_SEND_CONNECTION` / `SERVICEBUS_LISTEN_CONNECTION` already exist in .env.example, README and docker-compose.yml | CONFIRMED | .env.example:39-40 (empty), README.md:68-71, docker-compose.yml:217-218 (notification-worker) |
| 3 | architecture.md §4: Basic for dev, Standard in Azure, with no connection strings in Azure config | CONFIRMED | architecture.md:93 (Queue row) and the Secrets row ("Key Vault + managed identities; no connection strings in config"); implementation-handoff.md:66 |
| 4 | The Notification Worker is both the sender and the receiver | CONFIRMED | architecture.md:29 "Service Bus (send and receive)"; NIS-18's description |
| 5 | NIS-18 depends on NIS-33 | CONFIRMED | nis-18 frontmatter `dependencies: NIS-2, NIS-5, NIS-33` |
| 6 | NIS-25 reuses this module | UNRECORDED on NIS-25 | The NIS-25 card names "Service Bus Standard with `email-outbound`". It does not mention NIS-33 or a shared module (`grep -n "module\|NIS-33"` on the card prints nothing) |
| 7 | The forest tool is not adopted | CONFIRMED | `ls tools/forest`: No such file or directory |
| 8 | Azure CLI is not installed on John's Mac | CONFIRMED | `which az`: "az not found" |
| 9 | `.env` is gitignored | CONFIRMED | .gitignore: `.env`, `.env.*`, `!.env.example`. The repo is public (`gh repo view --json visibility`: PUBLIC) |
| 10 | Push protection covers a leaked key | PARTLY | `gh api repos/{o}/{r}`: secret_scanning and push_protection are `enabled`; `non_provider_patterns` is `disabled`. Whether GitHub's Azure Service Bus connection-string pattern is push-protected is UNCHECKABLE here (GitHub "Supported secret scanning patterns" page) |
| 11 | The guard test runs in CI "if the runner has az (ubuntu-latest does)" | UNCHECKABLE / note | The existing `tools/dev/test-*.sh` scripts run in the REQUIRED `tools` job, which runs on **macos-latest** (ci.yml:61). The ubuntu jobs are `services` and `portal` (required) and `stack` (not required). A new required check is a ruleset change, which is gated (ci.yml:80 comment; CLAUDE.md gated steps). Whether az and Bicep are on the runner images is in the actions/runner-images readme, not checked. `az bicep build` downloads the Bicep binary on first use |
| 12 | Size S, "about 80-110 lines" | NOTE | card-plan.md:75: S is up to 100 lines and M is 101-300, so the estimate straddles the S/M line. counsel.md: the counsel does not sit "on S cards". The card description itself says "Counsel: yes" |
| 13 | Basic tier: about $0.05 per million operations, no hourly charge | UNCHECKABLE | Azure "Service Bus pricing" page. John or the Operator could check it |
| 14 | Basic supports queue-level SAS rules, maxDeliveryCount, DLQ on expiry, `minimumTlsVersion`, `disableLocalAuth` | UNCHECKABLE | learn.microsoft.com "Service Bus premium and standard tiers" / tier comparison, and the ARM reference for `Microsoft.ServiceBus/namespaces` and `/queues/authorizationRules` (API version to pin) |
| 15 | A `listKeys()` in outputs is kept in deployment history | UNCHECKABLE (docs) | Bicep linter rule `outputs-should-not-contain-secrets`, on learn.microsoft.com |
| 16 | Basic's quota covers about 1,842 commands per drop (NIS-18 note) | UNCHECKABLE | "Service Bus quotas" page. The plan does not mention it, but NIS-18's 2026-12-05 note asks for it |
| 17 | The emulator needs 8 GB or more | AS STATED (John) | README.md:66, journal 2026-12-05, handoff:66 all say "8 GB+". No measurement exists in the repo |

## What the material leaves out (facts)

- **Another reader of the queue: the dead-letter count.** contracts/account-api.openapi.yaml `/ops/dead-letters/summary` returns
  `emails.count`, "Service Bus · last 24 h" (NIS-4 note). NIS-17 (Mock CIS, Services) owns the dead-letter summary (card line 27), and
  NIS-6 says "Dead-letter counts come from Kafka and Service Bus, not a table". The plan has only two principals, `send` and `listen`,
  both for the Worker. It does not say what NIS-17 reads the DLQ count with, or with which rights.
- **The `.env` location per worktree.** The root checkout has no `.env` (`ls` shows no such file). `bootstrap-worktree.sh:11` copies
  `.env.example` into each worktree, so each one starts with empty Service Bus values. lane-stack.sh:58 reads `$ROOT/.env`. NIS-18's
  worktree will need the `env` step run against its own `.env`. The plan covers this under NOT DOING.
- **Who holds the queue properties.** Two holders today: the emulator config.json, and the module this card adds. The values are not in
  a contract or the architecture doc. NIS-5's contract and NIS-18 hold only "max 5 deliveries" (and Kafka's 3, which differs: NIS-5
  investigator). The TTL of PT1H means an email command dead-letters after an hour of SMTP outage. No doc states that as intended.
- **Naming and region.** No doc holds a resource-group name, a region or a `upd-` Azure naming rule
  (`grep eastus|rg-upd|subscription` over docs and the cards prints nothing relevant). `upd-` is used today for compose project names.
  The plan decides `rg-upd-dev`, eastus2 and `sb-upd-dev-<uniqueString>`, and NIS-25 has not chosen its own.
- **Inherited rules it obeys:** never-exempt 1 (a secret in code, logs, the repo or its history; CLAUDE.md, card-review.md §1).
  Reason: one leak on a public repo is ruinous. Gated: creating Azure resources that cost money and deleting a resource group
  (CLAUDE.md). Reason: cost and irreversibility. "Prove each guard by deleting it" applies because the card is flagged. Log ids,
  never secrets.
- **Files that other open cards also touch** (from the board; no forest tool): README is named by NIS-15 and NIS-19 (In Progress),
  and by NIS-20 and NIS-32. `.env.example` by NIS-15 and NIS-19 (In Progress). `tools/dev/` by NIS-15, NIS-20 and NIS-42. Only NIS-33
  names `ci.yml` and `infra/` (`infra/` does not exist yet).
