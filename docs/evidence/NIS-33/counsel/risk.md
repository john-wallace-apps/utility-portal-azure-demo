# NIS-33 counsel: Risk steward

Plan at 34e8bb1 (dev Service Bus Basic namespace, email-outbound queue, keys in .env). I used the Investigator's report as fact.

## Read

Only never-exempt class 1 (a secret in code, logs, the repo or its history) is in play. The repo is PUBLIC (Investigator #9), so one
pushed key is in the history for good. Rotating the key revokes it, but the leak still counts as an occurrence. Classes 2 to 4 are not
touched: the queue carries sample-data email commands, and an expired command dead-letters instead of vanishing
(`deadLetteringOnMessageExpiration`). Everything else here can be undone (`down`, renewing a key). So rigour goes on the path a key
takes from `az` to disk. The rest needs speed, not ceremony.

## How it could malfunction, step by step

1. **The `env` step writes a key to a tracked file.** The plan has `env` take any target path ("the given .env", NOT DOING: "the
   script takes a path"). A Services agent runs `servicebus-dev.sh env docs/evidence/NIS-18/env.txt`, or makes a typo, and the next
   `git add -A` commits the key. Guard (d) (a `git ls-files` grep in CI) only finds it **after the push**, once the key is already in
   public history. Push protection is PARTLY confirmed: whether GitHub's Service Bus pattern is push-protected is UNCHECKABLE
   (Investigator #10). Nothing in the plan *prevents* this.
   **Fix (about 3 lines):** `env` refuses any target unless `git check-ignore -q <path>` succeeds. Put the temp file beside the target
   as `.env.tmp.XXXX`, which `.env.*` already ignores, and remove it in a `trap`. A crash then leaves only an ignored file.
2. **An agent prints a key into its transcript or into evidence.** For example `grep SERVICEBUS .env`, `docker compose config`,
   `docker inspect`, or `az ... keys list` without `--query`/`-o tsv`, or with `--debug`. The plan covers the script itself (no echo,
   no `set -x`) but not the humans and agents around it. **Fix: README and script header text only.** Read keys only through the
   script; never cat or grep `.env`; never use `--debug` on `keys list`. For the live check, evidence records message ids and counts,
   never a connection string.
3. **`down` deletes the wrong resource group.** `az group delete` cannot be undone. Today `rg-upd-dev` is hard-coded and nothing else
   uses it. But NIS-25 (the Azure environment, via `azd`) has not chosen its resource-group name (Investigator: naming is decided only
   here). If the two names ever meet, `down` destroys the demo environment the night before. **Fix (about 2 lines):** `down` checks the
   group's tag `purpose=nis-dev-delete-after-demo` before deleting, and refuses otherwise. `up` prints the subscription name before
   creating anything, so the money lands where John expects.
4. **NIS-25 reuses the module with the dev default.** `sasPolicies` defaults to `true`. If NIS-25 forgets to set it, the Azure
   namespace gets SAS keys with local auth enabled, which breaks the architecture rule "no connection strings in Azure config"
   (flagged path: `infra/**` identity). **Fix:** make the safe value the default. Set `sasPolicies` default false, with
   `disableLocalAuth = !sasPolicies`, and have the dev params pass `true` explicitly. The cost is zero.
5. **Scope creep at NIS-17 (Mock CIS: owns the dead-letter summary).** NIS-17 needs a dead-letter count (Investigator, "another
   reader"). Exact counts through the administration API need **Manage** rights, so the easy path later is "add a Manage rule" or "use
   the root key". Guard (b) ("never Manage") will then fail. That is the guard working, not a bug. Say so in the test's message and put
   a note on NIS-17: count by peeking the DLQ with `listen`, or ask for a scoped decision. Never use the root key.

## Ceremony check (what to drop or shrink)

- **The listKeys-in-outputs guard (a):** deployment history is inside John's subscription, not the repo or logs, so it is not class 1
  as written. Keep it, because it costs one assertion, but do not build more around it.
- **Wiring the Bicep test into CI:** the required `tools` job runs on macOS, and a new required check is a gated ruleset change
  (Investigator #11). Run the test locally and in the PR evidence. Add it to an existing job only if `az` is already there. Do not
  create a new required check for a four-day demo.
- **Guard (d) has two traps.** It will match its own pattern string, and any placeholder written as `SharedAccessKey=<key>`. Exclude
  the test file, and keep the placeholders empty, as `.env.example` already does. Note: it is detection after the fact, not
  prevention. Item 1 is the prevention.
- **Writing the `.env` line:** base64 keys contain `/ + =`, so `sed s/.../$conn/` can corrupt `.env` or keep the old value without
  saying so. Rebuild the file with awk or a loop, not sed.

## Flagged-path discipline

The card is flagged, so prove each guard by deleting it and watching a test fail. The plan lists guards (a) to (d) but does not say they
will each be proven by deletion. Add that, and add the item 1 guard. A non-ignored target must be refused; prove it with a scratch path.

## Recommendation (ranked)

1. `env` refuses a target that git does not ignore, and its temp file is ignored and trapped. This is the one prevention for class 1
   on a public repo. About 3 lines.
2. `down` checks the tag before deleting. Make `sasPolicies` default to the safe value. About 3 lines.
3. Add a "never print a key" note to the README and the script header, and say that every guard is proven by deletion. Text only.

None of the three adds a mechanism outside the card. Item 1 replaces relying on guard (d) for prevention. The size stays within S/M.
No never-exempt gap sits under NOT DOING: keeping SAS keys locally and leaving Key Vault out of dev are both acceptable, given item 1.

**Slope:** flat. The card is a small new module with one second holder of the queue properties, already recorded as debt.

**What would change my mind:** proof that GitHub push protection blocks a Service Bus connection string on this repo (a test push of a
fake key that gets rejected). Then item 1 becomes a nicety, not the prevention. Also, if NIS-25 commits to a resource-group name that
can never be `rg-upd-dev`, the tag check is optional.
