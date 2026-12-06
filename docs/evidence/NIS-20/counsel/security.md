# NIS-20 counsel: Compliance and security (Plan v1 at 6f1d56f)

2026-12-05, plan mode. Read-only. Trigger: storage credentials, managed identity, Key Vault.

## Read

The credential design is right. A connection string locally, endpoint + DefaultAzureCredential in
Azure, no key in Java or application.yml, and tests taking AzuriteContainer's own connection string
together meet NIS-25 AC #2 and CLAUDE.md. Class 2 is untouched: the watcher has no web server
(`web-application-type: none`) and no endpoint. Class 4 risk is low because the payment file has no
names, addresses or emails (columns: payment_id, account_id, amount, paid_on, method). The gaps are
at the edges the plan adds. A writer you can't trust (the SFTP user) now feeds a container that
holds every secret the processor has. A two-branch credential choice can also drift into Azure with
a connection string.

## Smallest right version (about +15 code lines, 2 tests; stays in M)

1. **Landing reads only regular files, and never follows links** (FIX at build, class 1).
   SFTP lets the demo user create symlinks (`ln -s` in an sftp session). The landing loop reads the
   shared volume inside the watcher container. So `PAY-20261209.csv -> /proc/self/environ` would be
   uploaded to the inbox blob. That blob holds PAYMENT_DB_PASSWORD, CIS_CLIENT_SECRET and the storage
   connection string. It fails BAD_HEADER and then sits in the inbox, readable by anything with
   Azurite access. Guard: `Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)`, and open the file with
   `NOFOLLOW_LINKS`. Skip anything else, logging its length but not its name. Add it as guard (5) to
   the plan's guards proven by deletion, with one test that drops a symlink. The impact is local
   only, but one occurrence is a secret in a blob, and the fix is one line.
2. **Exactly one credential branch, chosen out loud** (FIX at build).
   Fail at start if both PAYMENT_STORAGE_CONNECTION_STRING and PAYMENT_STORAGE_ENDPOINT are set, or
   neither. At start, log the branch by name only: `storage auth: connection-string|managed-identity`.
   Never log the value, and never log an exception's message from connection-string parsing; log its
   class, as PaymentFileJob:53 does. Without this check, a connection string in a Container Apps
   setting silently wins in Azure and breaks NIS-25 AC #2, with nothing in the logs to show it.
3. **Untrusted names stay out of logs until they pass the name rule** (FIX at build, matches existing
   code). PaymentRunService:79 deliberately logs a refused name's *length*, not the name. Landing and
   the watcher see names before that check, so do the same: log the name only once it matches
   `PAY-YYYYMMDD.csv`. Otherwise log its length. This stops log injection (a newline in an SFTP file
   name). The plan's "logs: blob name" holds only after validation.

## Notes for the build, not changes

- **Azurite key.** It is Microsoft's published dev key, not a secret. Still, put it in compose as an
  overridable `${PAYMENT_STORAGE_CONNECTION_STRING:-...}`, with a comment saying "Azurite well-known
  dev key, public, local only". Add the same line to .env.example. GitHub secret scanning or push
  protection may flag `AccountKey=` (my guess, not checked). If it does, dismiss it as a false
  positive with that reason. Do not rename the key to dodge the scanner.
- **Permissions (Investigator #10).** Fix the landing delete through a shared group: chown-inbox.sh
  makes the inbox group-writable for a gid the watcher's uid 10001 also joins. Do not run the
  watcher as root, and do not chmod 0777 the inbox; either one widens the blast radius of item 1.
- **Containers stay private.** Create them with no PublicAccessType (the SDK default). In Azure,
  prefer that NIS-25 creates them and the job's identity only needs **Storage Blob Data Contributor
  scoped to the two containers**. Read, write and delete are all needed, so Reader is not enough.
  Hand that role scope to NIS-25/NIS-29 as a seam fact. DefaultAzureCredential with a user-assigned
  identity needs AZURE_CLIENT_ID; that is for NIS-29.
- **CI.** The test dependency `org.testcontainers:azure` needs no new secret or workflow
  permission. Good.

## Slope

CLEAN for my seat. Each fix lives in the class that owns the concern (landing, BlobConfig) and adds
no mechanism. Item 3 reuses a rule the code already follows instead of inventing one.

## Recommendation

Go with Plan v1 plus items 1 to 3, all on this card. Doing nothing about item 1 costs little in
probability (the SFTP user is John) but is class 1 in kind, and the fix is one line. That is why
it is not deferred.

## What would change my mind

- On item 1: if the landing loop moved to its own container holding only the storage credential (no
  DB or CIS secret), the symlink would expose much less. I would still keep the NOFOLLOW check.
- On item 2: if NIS-25 already fails the deploy when any `*CONNECTION_STRING` app setting exists,
  item 2's start check would only be defence in depth.
