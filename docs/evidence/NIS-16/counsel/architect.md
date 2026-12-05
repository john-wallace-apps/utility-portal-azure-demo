# NIS-16 counsel: Architect

Mode: plan. Material: the NIS-16 plan at 91c342a, plus the Investigator's report (its corrections are taken as fact).

## My read

The shape is right. The plan crosses only ratified seams (cis-internal.openapi.yaml, database.md / V1), adds no contract or schema change, and puts the audience-and-role rule in one module that NIS-14, NIS-15 and NIS-17 will reuse instead of copying. That rule's one home is architecture §5. Config is all env, so it fits ADR-006. Three weak spots remain. The response shapes are hand-copied from the yaml with nothing checking them. The account check repeats the FK. Two Azure assumptions are left unstated.

**Challenging the frame.** I tried three other framings:
- One whole-batch transaction instead of a transaction per row. The contract rules it out ("each row commits on its own").
- Leave identity to APIM. Architecture §5 rules that out: every service validates the JWT itself.
- Inline security in mock-cis. This one is weaker than the plan's choice: it would make NIS-14 move a flagged guard later and prove it again.

So the core frame holds. **One source is being ignored, though: the yaml as a test oracle.** The plan treats cis-internal.openapi.yaml as a document to copy from: the DTOs, the enums (POSTED/DUPLICATE/ACCOUNT_NOT_FOUND, ACTIVE/INACTIVE, the Commodity values, the payment method) and the required fields. That creates a second holder of every shape. NIS-4 left this exact gap on purpose ("NIS-14/16 can add a contract test", NIS-4 plan, NOT DOING). NIS-15 AC #3 already asks for "contract tests against the OpenAPI spec". contracts-java already has the pattern: `RecordSchemaParityTest`, networknt json-schema-validator at test scope, and the contracts directory mounted as a test resource because it sits outside the Docker context. The Investigator's "what the material leaves out" list shows one instance already: `AddressCheckResult.services` is required, and the plan never mentions it. A spec check catches that kind of miss for free.

## The smallest right version (in ranked order)

1. **Check every response in the Testcontainers tests against the yaml (about 60-80 lines, in test-support so NIS-15 reuses it).** Add a helper that loads `contracts/cis-internal.openapi.yaml` (the same test-resource mount as contracts-java) and validates each response body against its operation's schema for the status returned. Then the yaml stays the one home of the shapes, and the Java records are derived and checked, never trusted. Grade it MINOR, fixed in this card: two holders (the yaml and the records), no measured half yet. It replaces nothing because there is no checker today. If we do nothing: the first drift shows up when NIS-15 or the portal calls the endpoint, which may be at the demo.

2. **Let the constraints decide both row outcomes, and drop the account pre-check.** Do a plain INSERT. A violation of `payment_pkey` gives DUPLICATE. A violation of the FK (`payment_account_id_fkey`, the default name) gives ACCOUNT_NOT_FOUND. Match on the SQLState plus the constraint name, never a broad catch. This deletes a read that repeats the FK. It also settles the precedence the Investigator found open, in a way the database guarantees: Postgres checks the unique index as the row is inserted, and the FK only after the statement, so an existing paymentId is always DUPLICATE. The whole-batch pre-validation still repeats the CHECKs, and that repetition is justified (a bad row is a 422, never a mid-batch 5xx). The account check had no such justification.
   - Both constraints are unnamed in V1, so their names come from convention. Add one test that reads `pg_constraint` and asserts both names. Then a renamed constraint fails a test instead of silently turning DUPLICATE into a 5xx.
   - The read of the original's runId and postedOn runs **after** the failed row's transaction has rolled back (a new TransactionTemplate call). A read inside it hits the aborted-transaction error. The plan should say so.

3. **Write down the Azure assumptions so the Platform cards build to them (plan text only, no code):**
   - **Entra tokens.** In Entra, `aud` is the app ID URI or the appId GUID, never `cis-internal`. Managed-identity tokens are v1 by default, so the issuer is `https://sts.windows.net/<tenant>/` unless the app registration sets `accessTokenAcceptedVersion: 2`. The plan's env (`CIS_INTERNAL_AUDIENCE`, `USER_AUDIENCE`, a separate `JWT_ISSUER_URI` and `JWT_JWK_SET_URI`) already allows for this. Say it in the README and send it to NIS-26 (Entra), so nobody hard-codes `cis-internal` in Bicep.
   - **The Postgres credential.** database.md lets NIS-34 (Azure Postgres roles) choose "managed identity or a Key Vault password". A static Hikari password survives only the second option. Entra auth for Postgres needs a token-refreshing plugin, which the plan does not include. State "Azure: a Key Vault-referenced `CIS_DB_PASSWORD`" and tell NIS-34. If we do nothing: NIS-34 may pick managed identity, and mock-cis fails at its first connection in Azure.

## Smaller points (plan text, no debate needed)

- **Shared files.** Add COPY lines to `services/Dockerfile` for `service-security` and `test-support`, or every image build fails. NIS-6 hit exactly this; see its comment in the Dockerfile. The parent pom gives web and actuator to every module, which is fine for service-security (it needs servlet security). test-support should not be repackaged.
- **Lane ownership.** lanes.md lists no owner for the two new paths. Add `services/service-security/` and `services/test-support/` to the Services row in this PR. Under the project rule this is a change to `docs/process/**`, so tell the roster when it lands.
- **The second DB bootstrap.** test-support's `ServiceDatabase` sits beside Data's `SchemaDatabase`. Grade it MINOR, and card it, because it is not this lane's path: Data switches `db-schema-tests` to `ServiceDatabase` and deletes `SchemaDatabase`. Don't just record it as a gap.
- **Where the contract and the build disagree. Record these, no card now:**
  - (a) `PaymentBatch.runId` is "Opaque" in the yaml, yet AC #8 makes a non-uuid runId a 422. Only NIS-19 calls the batch, and it sends uuids.
  - (b) `/contact` says "Notification Worker only", but §5 gives all three clients one role, so nothing can enforce it.
  - Both belong to a later contract-wording card, which is a gated step. If we do nothing: one caller follows the yaml's words and gets a 422 (a); the description promises an isolation that does not exist (b).
- **The summary-selection rules** go in the mock-cis README as well as a code comment, so NIS-15 reads them without opening Java.

## Slope verdict

Good slope: one guard module and one test harness replace four cards' worth of JWT and container setup. Item 1 stops the hand-copied shapes from becoming the next holder that NIS-15 and NIS-17 inherit. Items 1 and 2 add about 80 lines and delete one repository read. The total stays inside the L band.

## Recommendation

Proceed with the plan, amended by items 1 to 3 and the smaller points.

## What would change my mind

- **On item 1:** if the networknt validator cannot resolve the yaml's `$ref`s across files (cis-internal refers to account-api's `Money`) within about an hour. Then fall back to an enum-and-required-fields parity test per record, about the size of `RecordSchemaParityTest`.
- **On item 2:** if Postgres's order of checks were not deterministic. As far as I know, the unique index is checked during the insert and the FK at the end of the statement. That is from memory, not tested here, and the first test run would settle it.
