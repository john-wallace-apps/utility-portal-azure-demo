# NIS-33 counsel: Operator (plan mode)

Plan: NIS-33 at 34e8bb1 (the dev Service Bus namespace, Basic tier, with the email-outbound queue). Read 2026-12-05, using the
Investigator's report. I had no web access and ran nothing against Azure, so the Azure facts below are from memory and marked as such.

## My read

This is the right resource at the right tier. It also takes a load off Docker Desktop's 8 GB, because the emulator never runs.

**Cost.** Basic has no hourly charge. Billing is per operation: about $0.05 per million, from memory, UNCHECKED (the Azure "Service
Bus pricing" page). One demo drop is about 1,842 emails. At about 4 operations each (send, receive, complete, plus overhead) that
is under 10k operations, a fraction of a cent. An idle namespace costs nothing.

The only runaway is a worker bug that spins on receive. At about 1,000 operations a second that comes to about $4 a day: bounded,
and noticed on the bill. Leaving the namespace up costs nothing. The reason to delete it after Tuesday's demo is the live keys, not money.

The quota is no issue at this volume. From memory: a 1 GB default queue size, and about 100 connections on Basic. This answers the
quota question in NIS-18's note.

**Basic's limits** (from memory, check them against the tier comparison page). Basic has no duplicate detection, scheduled
messages, sessions, transactions or topics. The plan uses none of them, and NIS-18 de-duplicates on the event id in its own code,
so that is fine.

The limit that matters is for NIS-18 (Notification Worker), not this card. Without scheduled delivery, an abandon is redelivered at
once. Max delivery 5 then burns through in seconds: a 10-second Mailpit or SMTP outage dead-letters every email in flight.
NIS-18 should know this before it plans its retry.

## What the plan misses (operations)

1. **Wrong subscription.** `az login` may show John more than one subscription, and the plan's create goes to whichever is the
   default. The first create is the gated step, so John's word must cover *where* as well as *whether*.
   Smallest fix: `up` prints the subscription name and id (neither is a secret) and runs only when `AZURE_SUBSCRIPTION_ID` is set
   in `.env` and matches, passing `--subscription` explicitly.
   A fresh or trial subscription may also fail the first deploy with `MissingSubscriptionRegistration`. In that case run
   `az provider register --namespace Microsoft.ServiceBus` once. Put that in the README, not in code.

2. **`down` deletes a resource group by name.** It should refuse unless the name is `rg-upd-dev` and the group carries the
   `purpose=nis-dev-delete-after-demo` tag. That way NIS-25's azd group, or anything else, can never go by a typo.
   It should run without `--no-wait` and then show that `az group exists` returns false. A deletion that was never confirmed is
   the absent signal that reads as fine.

3. **"A green deploy is not evidence" applies here too.** The static test checks the template, not what Azure built. The live
   check should also record `az servicebus namespace show --query "{sku:sku.name,tls:minimumTlsVersion}"`, and
   `az servicebus queue show --query "{max:maxDeliveryCount,dlq:deadLetteringOnMessageExpiration,ttl:defaultMessageTimeToLive}"`,
   and the list of authorization-rule names. None of those outputs holds a key.

4. **One shared queue, several possible consumers.** Every stack whose `.env` holds the listen string runs a worker that competes
   for the same `email-outbound` queue. NIS-18's integration test competes with it too. The result is a test message eaten by a
   running worker, or an email sent from another stack's Mailpit.
   What limits this today: each worktree's `.env` starts empty (bootstrap-worktree.sh copies `.env.example`), so only a worktree
   that ran `env` has the string.
   Smallest fix: a README line saying one worker at a time against the dev namespace. Also, the live check must drain its own
   dead-lettered test message at the end, or `/ops/dead-letters/summary` will show a stray email dead-letter during the demo.

5. **A silent skip.** NIS-18 AC #4 skips the integration test "when no connection string is set". A skip that passes is green
   with nothing proved. That belongs to NIS-18: its PR evidence must show the test ran. One line on NIS-18.

6. **Same image locally and in Azure (a seam for NIS-25).** In Azure the worker uses managed identity. It then needs the
   namespace's fully qualified name and the queue name, not `SERVICEBUS_*_CONNECTION`. The env names that exist today cover only
   the local path.
   The queue-scoped string also carries `EntityPath=email-outbound`. The Java SDK rejects a different queue name given alongside it.
   This card should not decide the Azure env names. A note on NIS-18 and NIS-25 should, so the worker reads both shapes from day
   one. Otherwise the image works on the laptop and fails in Azure.

7. **Reading the dead-letter count (NIS-17, Mock CIS).** To my belief the admin client's queue runtime properties need the
   Manage claim. Guard (b), "never Manage", forbids that locally. The workable paths are peeking the dead-letter queue with listen
   rights (fine at demo volumes), or a management-plane read in Azure.
   Do not widen this card. Note on NIS-17 that guard (b) is where its choice will land.

**CI.** The test scripts run in the required `tools` job, on macos-latest. That runner image ships the Azure CLI (from memory).
Add the new test as a step in that job: no new check, so no change to the ruleset (a gated step).
`az bicep build` downloads Bicep on its first run. If that turns out flaky, grep the .bicep source instead.
Keep guard (d)'s pattern specific, for example `SharedAccessKey=[A-Za-z0-9+/]{40,}`, so the README placeholder and the test
itself do not match it.

## Smallest version that is right

The plan as written, plus points 1 to 4 above: about 15-25 more lines of shell, plus a README line. Points 5 to 7 are notes on
other cards, not code. That makes it S, at the top of the band.

## Slope

Flat. It adds one resource with no idle cost and removes the need for the emulator. The second holder of the queue properties is
minor debt, and the plan names it already.

## Recommendation, ranked (at most three changes)

1. Pin the subscription in `up`, and make `down` refuse a group that is not `rg-upd-dev` with the tag, then confirm the deletion.
   Reason: these are the only two ways this card can do harm in Azure.
2. Record the deployed state (sku, TLS, queue properties, rule names) as evidence, and drain the check's own dead-lettered message.
3. Leave notes on NIS-18 (immediate redelivery on Basic; the integration test must not pass by skipping), on NIS-18 and NIS-25
   (managed-identity env names, `EntityPath`) and on NIS-17 (the dead-letter count versus guard (b)).

## What would change my mind

- If John has exactly one subscription and it is a trial, point 1's pin is ceremony. A printed subscription name would be enough.
- If the pricing page shows a base charge for Basic, the namespace should be deleted each evening and recreated on demand
  (`up` then `env` takes a few minutes).
- If NIS-25 decides on a separate module, point 6 shrinks to NIS-18 alone.
