# NIS-4 counsel: Architect (2026-12-05, card at 05b3b80)

Inputs: the NIS-4 plan, UI restatement and Services resolutions (05b3b80); the Investigator's report;
`architecture.md`, ADR-006/007, `lanes.md`, `docs/contracts/*.md`, and cards NIS-3, 5, 6, 15, 21, 26, 27.

## Read

The plan is the right card in the right lane: a ratified spec, generated client and mocks (one home,
derived copies gitignored), and a public/internal file split that matches an exposure boundary
NIS-21 AC1 and NIS-27 AC2 already hold. The restatement closed the screen-level gaps well. What is
left sits at the edges: the Azure side of the seam (APIM, Entra) and a few facts that are still held twice.

## Ranked changes (at most three)

1. **Settle the spec's shape against APIM before ratifying; ratifying fixes it in place.**
   - *Version.* UNCHECKED, a guess: I am not sure APIM's OpenAPI import fully accepts 3.1. It may
     drop or reject 3.1-only forms such as `type: [string, "null"]`, which D2 and D13 need. Read
     Microsoft's "API import restrictions and known issues" page (no Azure resource needed) before
     choosing 3.1 or 3.0.3. Changing version after ratification touches every nullable field.
   - *Roles.* The plan says "OpenAPI has no role construct". That is wrong for 3.1: a security
     requirement on a non-OAuth scheme may list role names (`security: [{bearerAuth: [ops-admin]}]`).
     Use that as the one home and drop the `x-required-role` extension and the role sentence in
     each description (three copies of one fact per operation). The extension is the fallback only if
     the APIM check forces 3.0.3.
   - *Servers.* Use `servers: [{url: /api}]` with paths relative to it (`/me`, `/ops/work-queue`),
     with no host and no port. APIM uses the server URL and its API suffix, so `/api` written in both
     places gives `/api/api`. Write on the card whether services serve under `/api` (no rewrite at
     the gateway). NIS-21 and NIS-27 both route on it.

2. **The account claim's name is configuration, not contract.** The contract names the claim
   `account_id`, which is Keycloak's protocol mapper. NIS-26 plans an Entra directory-extension claim
   and AC3 promises "no code change, only configuration". UNCHECKED, a guess: Entra emits extension
   claims under a different name (`extn.…`), possibly only in some token types. The spec should say
   "the account comes from a validated token claim (default `account_id`; name set by configuration)".
   In the same PR, fix `architecture.md` §5 ("the token's **subject**"), the conflicting holder
   (Investigator #5). Put a line on NIS-26: prove the claim early. The fallback that needs no custom
   claim is the Account Service mapping `sub`/`oid` to an account through the CIS. This is the most
   likely Monday surprise in this seam (ADR-006).

3. **One home per fact across the files.**
   - The internal file should `$ref` the public file's components (Money, Problem, Address,
     Statement, Payment, ServiceAddress), not redefine them. APIM imports only the public file, so
     that file stays self-contained and needs no bundle step.
   - The quarantine `reasonCode` should be an enum in the spec, citing `payment-file.md` as its
     source, not a free string. The UI maps codes to text, so a plain string makes the portal
     hand-copy NIS-7's list with no type check. NIS-7's restatement confirms the list.
   - Card lines for the other holders:
     - NIS-6: `database.md`'s `activity` columns `title, subtitle, chip` are display strings, and D4
       just put display text in the portal. The projection must carry D4's data fields.
     - NIS-7: `payment-file.md` lacks `RUNNING`, which the spec takes from `database.md` (Investigator).
     - NIS-5: it must match the status enum, the reason codes and `finalReading`.

## Notes (no change to the plan's shape)

- **Lane paths.** `contracts/cis-internal.openapi.yaml` appears in neither `lanes.md` nor
  `architecture.md` §8 (Investigator #12). Update §8 in this PR. `lanes.md` is Platform's
  (`docs/process/`), so get Platform's agreement on the card for a one-line edit (`contracts/*.openapi.yaml`).
- **AC1 "lint in CI"** cannot be checked yet, because no `.github/` exists (Investigator #13). Put a
  line on NIS-3: the portal job triggers on `contracts/**` as well, because generated types depend on
  it. Otherwise a spec-only PR skips lint.
- **Two backends, one public file.** Record on the card that `/api/ops/**` goes to the Mock CIS and
  everything else to the Account Service, by path prefix (NIS-21 already says so; NIS-27 needs the
  same, plus an `ops-admin` check per operation or by prefix).
- **`correlationId`.** The example `corr-7f3a9c21-0b6e` is not a trace id, but `architecture.md` §6
  says the correlation id is the W3C traceparent. Define it in the spec as the trace id; the UI
  chooses how to show it.
- **NIS-15.** NIS-15 AC3 already holds "contract tests against the spec" (Investigator #19). Correct
  the NOT DOING line to name NIS-15.

## Frame challenge

- **Three files by backend** (customer, ops, internal): this gives a clean APIM API per audience, with
  `validate-jwt` required-claims on the ops API. It costs a shared-components bundle step and two
  generator inputs; prefix routing plus per-operation policy gets the same result. Rejected.
- **One tagged file:** an exposure path (class 2). Rejected, as the plan says.
- **Generating Java models from the spec** to remove the Java enum holders: this is NIS-5's
  `contracts-java` and NIS-15's contract test's job, not this card's.

**The frame holds**, with the facts in change 3 given one home. Grade: request status is held in 4
places (spec, event schema, DB check, Java enums), and there is no measured signal (no history yet).
That makes it **MINOR**, as the plan says; fixed in the card through the card lines above.

## Smallest right version, slope, recommendation

- **Size.** The plan as written plus the three changes. Net yaml roughly unchanged: `$ref`s and the
  standard role list remove lines, and the claim sentence and enum add about 20. Still band L.
- **Slope.** Flat to improving: it removes the prose contract and adds no mechanism.
- **Recommendation.** Proceed. Make change 1's version check before the yaml is drafted (about 10
  minutes of reading). Make changes 2 and 3 in the yaml and docs, and add the card lines.

**What would change my mind:** if Microsoft's page shows APIM imports 3.1 cleanly and NIS-26 shows
Entra emitting `account_id` as-is, changes 1 and 2 shrink to one sentence each. If the Pragmatist
shows the internal `$ref` breaks a tool on the critical path, I would accept duplication in the
internal file, with a lint rule or note.
