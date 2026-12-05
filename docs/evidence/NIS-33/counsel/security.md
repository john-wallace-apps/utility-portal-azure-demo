# NIS-33 counsel: Compliance and security (plan mode, 2026-12-05)

Card: NIS-33 (a dev Service Bus Basic namespace with the email-outbound queue, for local runs). Plan at 34e8bb1.

## Read

The plan is sound on the main points. The keys are queue-scoped (send and listen, never Manage, never the root key). No
`listKeys()` goes in outputs. The keys live only in a gitignored `.env` (`.gitignore` has `.env` and `.env.*`, checked).
Azure moves to managed identity in NIS-25. CI needs no Azure credentials for a static Bicep test, so `permissions:
contents: read` stays and no OIDC or stored secret is added: this is good, and the plan should say it out loud. The worker
exposes only `/actuator/health` (notification-worker application.yml:9), so the env values are not reachable over HTTP.

The repo is **public** (Investigator #9). A connection string in any pushed commit, PR branch included, is exposed at once,
and rewriting history does not take it back. Four gaps:

1. **The likeliest leak is an agent transcript, not git.** These sessions are logged. `cat .env`, `docker compose config`
   or `docker inspect` on the worker, `az ... keys list` without `--query`, or a failing `az` call under `set -x` puts the key
   into a tool output. The plan says "never echoed" for the script only. Fix: the script asks `az` for exactly
   `--query primaryConnectionString -o tsv` into a variable. It writes with the `printf` builtin under `umask 077` to a
   `mktemp` file next to `.env` (that name is gitignored by `.env.*`), then `mv`. The key is never an argv to `sed` or another
   child process. Verifying it means checking presence (`grep -c '^SERVICEBUS_SEND_CONNECTION=Endpoint=sb://'`), never
   reading the value. Put that rule in the README and on the card for NIS-18's holder too. Today's `.env` files are 0644
   (`ls -la wt/*/.env`). The plan's chmod 600 is right.
2. **Guard (d) as written trips on itself, and it comes too late.** `RootManageSharedAccessKey` appears in this card, the
   README wording AC #2 implies, and the test script itself, so a name match fails or gets an exclude list. Match the
   *value* shape instead: `SharedAccessKey=[A-Za-z0-9+/]{43}=`, over the git-tracked files (`git ls-files`). It is also
   detection after the fact: by the time CI runs, the push is public. Prevention is push protection (enabled; whether it
   covers this pattern is UNCHECKABLE, Investigator #10) plus not printing the key at all (point 1). So the README's leak
   response must be **rotate first** (`az servicebus queue authorization-rule keys renew --key PrimaryKey`, then `env` again),
   not "remove the commit".
3. **Prove the no-echo guard with a test (flagged path).** Put a stub `az` first on `PATH` that returns a fake key. Run
   `servicebus-dev.sh env <tmp .env>`. Assert the fake key is absent from stdout and stderr, present in the file, the file
   mode is 600, and other lines are unchanged. Delete the `--query`/redirect and watch the test fail. This runs in the
   existing macOS `tools` job with no `az` install and no credentials, which also answers Investigator #11 (no new
   required check, so no gated ruleset change).
4. **Secure default for the reuse.** `sasPolicies` defaults to `true`. If NIS-25 forgets to set it, Azure gets SAS keys
   against architecture.md's "no connection strings". Default it to `false`, and when false set `disableLocalAuth: true`
   (that also disables the root key). The dev param file sets `true`.

**Not this card, but do not let it drift:** NIS-17's dead-letter count (Investigator, "another reader"). SAS gives no
read-only right. Runtime counts through the admin API need **Manage**, and `listen` can also *consume* the live queue. Add
a NOT DOING line: "The DLQ count reader is NIS-17's decision; never the root key and never a Manage policy in `.env`.
Peeking `$DeadLetterQueue` with `listen` is enough for 'last 24 h'." If we do nothing: NIS-17 may reach for the root key,
the one key that can delete the queue.

Data: messages carry sample data only (fake brand), and the TTL is PT1H with dead-letter on expiry, so dead-lettered
messages stay until the namespace is deleted. That is acceptable for sample data. Evidence must not paste message bodies
or `az` JSON unredacted.

## Smallest right version

The plan as written, plus points 1-4: about 15-25 more lines (the stub test about 25, which sits beside the code band).
Still S/M as the Investigator noted.

## Slope

Neutral. The module removes the emulator need. The value-pattern guard replaces a name grep, so no new mechanism is added.
The no-echo test is the flagged-path proof, not an extra rule.

## Recommendation (ranked)

1. No-echo discipline in the script and for agents, proved by the stub-`az` test (points 1 and 3).
2. Guard (d) on the key's value shape, and rotate-first as the README's leak response (point 2).
3. `sasPolicies` defaults to false and is tied to `disableLocalAuth` (point 4), plus the NIS-17 NOT DOING line.

## What would change my mind

- If GitHub push protection is shown to block Azure Service Bus connection strings on this repo, point 2's urgency drops.
  Guard (d) could then go, leaving push protection as the gate.
- If NIS-25 is going to write its own module anyway, point 4 is moot.
