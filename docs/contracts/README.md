# Contracts

The three seams between lanes. Each is held by ONE card in the lane that acts last, and the other
lane restates it on that card before either side builds (`docs/process/lanes.md`, "Seams").

| Contract | Draft | Machine-readable (once ratified) | Holder | Restates |
|---|---|---|---|---|
| HTTP APIs (RATIFIED, NIS-4) | [account-api.md](account-api.md) | `contracts/account-api.openapi.yaml`, `contracts/cis-internal.openapi.yaml` | Services | UI |
| Events (RATIFIED, NIS-5) | [events.md](events.md) | `contracts/events/*.schema.json`, `topics.json`, `services/contracts-java`; lookup: `contracts/account-internal.openapi.yaml` | Services | Data, Notification Worker owner |
| Database (RATIFIED, NIS-6) | [database.md](database.md) | Flyway migrations per service | Data | Services |
| Payment file (RATIFIED, NIS-7) | [payment-file.md](payment-file.md) | `local/sample-files/` + parser tests | Data | UI (ops screen texts) |

A change to a ratified contract is its own card, with the same restatement, and counsel review
(`docs/process/counsel.md`).
