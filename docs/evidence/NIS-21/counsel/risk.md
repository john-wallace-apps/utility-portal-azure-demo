# NIS-21 counsel: Risk steward (plan at 6e63a2e, 2026-12-05)

## Read

The plan has the right shape. The gateway is defence in depth: NIS-16 makes every service check
audience AND role, so a request that slips past nginx to `/internal/**` still gets 401/403 at the
service. What this card actually owns for authorization is the **contents of the tokens**. One thing
here cannot be undone: **whatever the realm export puts into git history** (GitHub keeps PR refs even
after a squash merge and branch delete). Put the rigour there; everywhere else in this card a mistake
is fixed by recreating a local container.

## Failure walks (never-exempt)

**F1, class 1: the export carries signing keys and hashes (go to John: fix in this card).** Step 1 is
"build on a running Keycloak, export, trim, replace every secret with a placeholder". From memory (not
run): a `kc.sh export` realm file holds `components."org.keycloak.keys.KeyProvider"` entries. Those
are `rsa-generated` (`privateKey`, `certificate`) and `hmac-generated`/`aes-generated` (`secret`,
`kid`). It also holds each user's `credentials[].secretData`/`credentialData` (the hash and salt) and
every client's `secret`. The planned check is "no client secret or credential value is anything but a
`${…}` placeholder". That catches client secrets and passwords but **not the realm's private
signing key**, which is base64 with no PEM header, so push protection will not flag it either.
Anyone holding that key can mint a token that any stack importing this realm accepts, for any
`account_id` or role. Fix (small):
- (a) Export to the scratchpad, outside the repo. Copy only the trimmed file into the worktree, so no
  WIP commit ever holds the raw export.
- (b) Delete the KeyProvider components entirely (Keycloak generates fresh keys on import). Keep the
  `UserProfileProvider` component: it holds the admin-only `account_id` rule.
- (c) Make `test-realm.sh`'s secret check an allowlist. Fail on any key named `privateKey`,
  `certificate`, `secret`, `secretData`, `credentialData`, `hashedSaltedValue` or `salt` whose value is
  not `${…}`, and on any base64 run over ~40 chars.
- (d) Prove the check by deletion: paste a fake `privateKey` into the file and watch it fail.

**F2, class 2: jordan gets `ops-admin` (fix in this card; one assertion).** The token test checks that
jordan has customer, `account_id` and `account-api`, with "no cis-internal and no internal roles". It
never checks **no `ops-admin`**. One kcadm slip while building the realm (adding app roles to the
`default-roles-demo-utility` composite, or a group) gives every user `ops-admin`, and the realm is
exported from that state. Add both checks: jordan's token has no `ops-admin`, and the realm's default
role composite holds none of `customer`, `ops-admin`, `cis.internal` or `account.internal`. Prove it
by deletion (put `ops-admin` in the defaults and watch the test fail).

**F3, class 2: `account_id` silently user-editable.** Already covered: the admin-only profile plus the
account REST API test and its deletion proof. One trap that ties into F1(b): trimming the export must
not drop the user-profile component. If it does, either the attribute vanishes (fails closed, so
harmless) or Keycloak's `unmanagedAttributePolicy` decides. Pin `unmanagedAttributePolicy` absent or
`DISABLED` and `registrationAllowed: false` in the file. The existing deletion test covers the rest.

**F4, class 4: emails in Keycloak's log (cheap, fix here).** The plan's class-4 note covers nginx
only. Keycloak's default `jboss-logging` event listener logs `LOGIN_ERROR` at WARN with the typed
username, and `loginWithEmailAllowed` (on by default) means that can be `j.rivera@example.com`. Set
`loginWithEmailAllowed: false`, or drop `jboss-logging` from `eventsListeners`: one line in the file.
Separately, correct the plan's claim (Investigator #20). nginx's default log also carries referer, user
agent and X-Forwarded-For. None of them holds PII on these routes (the /api query params are only
`status`, `limit`, `requestId`; the OIDC callback goes to Vite, not nginx), so no fix there, only an
accurate note.

Class 3 is not touched.

## Ceremony to cut

- **CORS is not a never-exempt guard.** Auth is bearer-only with no credentials, so an evil origin
  that gets an ACAO header still has no token to send. Keep the evil-origin assertion (it is free), but
  take "the CORS origin map" off the prove-by-deletion list.
- The `:-local-only-…` compose defaults for the five secrets are fine (NIS-6 precedent, loopback only,
  and Azure uses managed identity, not these secrets). No more guarding is needed there.
- The new `stack` CI job inherits `ci.yml`'s top-level `permissions: contents: read` and needs no
  GitHub secrets. Keep it that way (workflow permissions are a flagged path). Do not add a job-level
  `permissions:` block.

## Smallest right version and size

The plan as written, plus F1 (a)-(d), the F2 assertions, and one realm line for F4. About +30 test
lines and 2 realm lines; the band does not move.

## Slope

Neutral. It adds no mechanism. F1(c) makes an existing check stronger rather than adding a new one.

## Recommendation

1. F1, fix in this card (irreversible: git history).
2. F2, fix in this card (class 2, one assertion plus a deletion proof).
3. F4, fix in this card (one line), and correct the nginx-log claim.

## What would change my mind

On F1: an actual 26.8 export, read at build, that holds no KeyProvider components or credential
hashes. Then (b) and the extra allowlist keys are moot; keep (a). On F4: Keycloak 26.8 not logging the
username on `LOGIN_ERROR`.
