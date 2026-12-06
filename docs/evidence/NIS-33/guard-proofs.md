# NIS-33 guard proofs (2026-12-05, Platform, nisource-interview-6a)

Each guard in `tools/dev/test-servicebus.sh` deleted (or its subject broken) in a scratch edit, the suite
run, the file restored, and the suite re-run green. Command shape: `sed -i '' '<mutation>' <file>;
bash tools/dev/test-servicebus.sh | grep FAIL; cp <backup> <file>`.

| Guard | Mutation | Result |
|---|---|---|
| 1a no listKeys | add `output k string = rules[0].listKeys().primaryKey` to the module | `FAIL: 1a: listKeys in infra/` |
| 1b never Manage | dev rule `listen` rights `['Listen', 'Manage']` | `FAIL: 1b: Manage in infra/`, `FAIL: 1b: a rule with rights other than one of Send or Listen` |
| 1b one right per rule | dev rule `listen` rights `['Send', 'Listen']` | `FAIL: 1b: a rule with rights other than one of Send or Listen` |
| 1b queue-scoped only | resource type `namespaces/queues/authorizationRules@` to `namespaces/authorizationRules@` | `FAIL: 1b: a namespace-level authorization rule`, `FAIL: 1b: the module has no queue-scoped rule resource` |
| 1c max delivery 5 | `maxDeliveryCount: 10` | `FAIL: 1c: maxDeliveryCount is not 5` |
| 1c dead-lettering | `deadLetteringOnMessageExpiration: false` | `FAIL: 1c: dead-lettering on expiry is not on` |
| 1d key value in tracked files | intent-to-add `leak-probe.txt` holding a key-shaped `SharedAccessKey=<43 chars>=` | `FAIL: 1d: a Service Bus key value in tracked files: leak-probe.txt` |
| 2a never prints a key | `echo "$send"` in `cmd_env` | `FAIL: 2a: env printed a key` |
| 2a .env mode 600 | temp file made by `: >` instead of `mktemp`, and `chmod 600` removed | `FAIL: 2a: .env is not mode 600` |
| 2a temp file removed | `mv` to `cp`, trap removed | `FAIL: 2a: .env is not mode 600`, `FAIL: 2a: temp file left behind` |
| 2b refuses a non-ignored file | the `git check-ignore` line replaced by `:` | `FAIL: 2b: env wrote to a file git does not ignore`, `FAIL: 2b: the refused file was changed` |

Two layers, noted honestly: mode 600 comes from `mktemp` (always 0600) AND the explicit `chmod 600`.
Removing only `chmod` passes, because `mktemp` still holds it; the proof removes both. (The first
attempt removed `umask 077` and `chmod` and passed for that reason; `umask` was then dropped as
redundant.)

After every proof: `bash tools/dev/test-servicebus.sh` -> `test-servicebus: all pass`.
