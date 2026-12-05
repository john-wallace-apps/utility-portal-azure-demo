# NIS-4 counsel: Compliance and security (2026-12-05, plan + UI restatement + resolutions at 05b3b80)

## Read
The plan is sound where it matters most. The account comes from the token. Another account's id gets 404, not 403.
Idempotency keys are per account. A token with no `account_id` claim gets 403. Ops `detail` carries ids and dates only.
Two spec files keep the portal and the APIM import away from `/internal/**`. Dropping `GET /api/service-requests`
removes one surface. I steelman option B: the file boundary does stop the *documented* exposure (APIM import, portal
generator). But it is not the exposure boundary at runtime. Two gaps remain, both class 2, and both are cheap to close
in the contract text now. After ratification each one would be a gated contract change.

**Gap 1: internal endpoints have no caller identity in the contract.** The draft says only "client-credentials token".
`/internal/accounts/{id}/...` takes the account id from the path. That is correct for a service caller, and it is
exactly the class-2 shape if any user token is accepted. The Mock CIS serves `/api/ops/**` (user JWTs, routed by the
gateway) and `/internal/**` (service tokens) in one process, with one Keycloak issuer locally. If the CIS checks
only "valid signature from our issuer", then jordan's customer token or the ops token opens any account's
summary on `/internal/**`. All it takes is a route there, and in Azure there probably is one. APIM Consumption
cannot reach a VNet-internal Container App. That is from memory, not checked against Microsoft docs today (Platform,
NIS-25/27, should verify). If it holds, the Mock CIS needs external ingress, and its `*.azurecontainerapps.io` FQDN
serves `/internal/**` straight from the internet, past APIM and past the two-file split. On that path the only guard
is the service's own token check.

**Gap 2: what the account claim is, and who can set it.** `architecture.md` §5 says "the token's subject". The draft
and NIS-21 AC2 say claim `account_id` (Investigator claim 5). Pick one in this PR. And the claim must be admin-set:
- **Keycloak:** a user attribute mapped to a claim is editable by the user in the account console if the
  user-profile config grants the user edit on it. Jordan edits his own `account_id`, signs in again, and reads
  account 0000-9999-99.
- **Entra:** a directory extension attribute is admin-set, so that path is safe if NIS-26 uses one.

## Smallest right version (about 20 yaml/md lines, plus about 6 lines of lint config)
1. **Name the audiences and roles in the security schemes.** Public file: `bearerAuth`, audience
   `account-api` (the name is Platform's choice), role `customer` or `ops-admin` per operation. Internal file:
   a different audience (e.g. `cis-internal`) plus a service-only role (Keycloak client role / Entra app role
   for the Account Service and Payment Processor clients). One sentence in each file and in the .md:
   *"A user token (customer or ops-admin) on `/internal/**` gets 403; a service token on `/api/**` gets 403."*
   NIS-15 and NIS-17 then test it, with the guard proven by deletion. NIS-21 and NIS-26 add the audience mappers.
2. **One sentence on the account claim:** "resolved server-side from the validated token's `account_id` claim. The
   claim is set by an administrator, never editable by the user." Fix architecture §5 "subject" in the same PR.
   Add a note to NIS-21 (Keycloak: attribute view-only for users) and to NIS-26.
3. **Make the lint carry the rule.** Set Redocly's built-in `security-defined` to `error`, plus one assertion that
   every public operation has `x-required-role`. That way a new operation cannot ship unsecured. The generator
   takes the public file by explicit path, so the internal file never reaches the portal bundle.

Smaller notes, no change to the plan's shape:
- Problem `detail` and 422 `message` never echo submitted values such as addresses or phone numbers. They end up
  in APIM, App Insights and browser logs.
- A malformed request id gets 404 too, not 400, so the 404 rule leaks nothing.
- `servers:` stays relative (`/api`), with no backend hostnames.
- Examples use `example.com` emails and 555-01xx phone numbers (the draft's (614) 555-0142 is already in that range).
- For NIS-5's counsel, not this card: the event payload carries addresses, a phone number and free-text meter notes,
  and class 4 lists addresses. Today "never log request bodies" is the only guard.

## Slope
Flat. This adds no mechanism. It makes the contract say what the services must enforce, and one lint rule replaces
review vigilance.

## Recommendation
Ratify with changes 1 and 2 written into the yaml and the .md. Both are class 2, and at plan time they go to John
("fix in this card", which I recommend, since they cost minutes). Change 3 is cheap; take it if the lint config is
being written anyway.

## What would change my mind
- If Platform confirms the Mock CIS gets internal-only ingress that APIM can still reach, change 1 drops from the only
  guard to defence in depth. I would still keep the sentence, because it costs one line.
- If Entra cannot emit `account_id`, the sentence becomes "mapped server-side from `oid`". It is still server-side and
  still admin-controlled.
