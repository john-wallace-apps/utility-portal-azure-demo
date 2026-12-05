# NIS-5 counsel: Compliance and security (2026-12-05)

Material: the NIS-5 plan, Data's restatement and Services' answers at d148f26; the Investigator's report. I also read events.md (draft), cis-internal.openapi.yaml, contracts/redocly.yaml, architecture.md (§security, lines 105-112) and the NIS-18, NIS-21 and NIS-27 descriptions. Azure facts below are guesses (no web access), and I say so where I use one.

## Read

The thin event is the right call for security. It takes addresses, phone numbers and meter notes out of Kafka, the `.dlt` topics and the consumer error logs. That matters because Spring Kafka's error handler logs the failed record, value included (from memory, not checked). With the thin event, a poison message logs ids only.

The cost is a new authorization surface, and the plan has not finished it.

1. **Identity for `account-internal` has no owner.** The plan names the audience and the role. But the identity cards, NIS-21 (local Keycloak) and NIS-27 (Azure API gateway), only cover `cis-internal`, and so does architecture.md:108 ("Internal endpoints accept only ... `cis-internal`"). Nothing yet says:
   - which client holds `account.internal`;
   - that the Account Service checks the audience per path;
   - that the new yaml is never imported into the gateway, APIM or `gen-api`.

   **Class-2 mechanism:**
   - Suppose one shared Keycloak "services" client gets both roles, or the Account Service has one JWT decoder that accepts both audiences.
   - Then the Notification Worker or the Payment Processor can read any request's addresses and phone.
   - In the worse case, a token issued for `/api` passes on `/internal` or the reverse.

   **Exposure (a guess):** APIM Consumption has no VNet. If so, the Account Service's ingress is external, and `/internal/**` can be reached at the Container App's address without going through APIM. The Mock CIS `/internal` has the same exposure today. Either way, the token checks inside the app are the only guard, so its negative tests are what protects us.
2. **The class-4 name guard is a denylist.** It misses the address parts NIS-4 uses: `city`, `state`, `postalCode`, and also `street`, `contact` and `mobile`. It also wrongly flags `notifyEmail` and `fileName` (Investigator). And `additionalProperties: false` sits on `data` only, so a nested object like `stop`, `start` or `finalBill` can take a stray `address` field without the schema noticing.
3. **No consumer compares the envelope's `accountid` with `data.accountId`.**
   - Mechanism: a producer bug sets them differently.
   - Effect: the Account Service applies a payment or a result to the wrong account's activity feed. That is a cross-account leak (class 2 and class 4).
4. **`reasonText` is free text a clerk types.** A clerk can write the customer's address into it ("we can't serve 118 Lakeview Dr"), and it goes into `rejected.v1`. No schema can stop someone typing. This is a residual risk for John to accept or not.

Secrets:
- The Mock CIS needs a client credential to get an `account-internal` token.
- Locally that is a Keycloak client secret. A realm export committed with `secret` values would be class 1, even for a dev-only realm.
- In Azure, the Mock CIS's managed identity with an Entra app-role assignment needs no secret. Who creates that assignment is unowned; it is Platform's job.

Out of scope, one line for NIS-18 (Notification Worker): the Service Bus email command holds the email address because it must. Name it as the one deliberate carrier, and don't log message bodies or dead-lettered bodies.

## Smallest version that is right (about +60 lines on the 450-650 band)

Ranked, at most three:

1. **Finish the identity in this card's contract and hand it out as AC lines.**
   - The new yaml's description copies the cis-internal text: "NEVER imported into the gateway or APIM, never read by the portal generator". It names its only caller, the Mock CIS. And it says the request id is trusted only because the caller is a service.
   - Replace architecture.md:108 with one small table of internal audiences (audience, role, the only client that holds it). That table becomes the one home; both yamls point to it. This replaces the sentence, it does not add a second copy.
   - AC lines:
     - **NIS-14 (Account Service):** each of these is a test proven by deletion. A customer token on `/internal` gets 403. An `account-internal` token on `/api` gets 403. A `cis-internal` token on `/internal` gets 403, because its audience is wrong. An unknown id gets 404. And the response is never logged.
     - **NIS-17 (Mock CIS):** compare the returned account id with the event's; on a mismatch, send the record to the `.dlt` topic and do not apply it.
     - **NIS-21 (Keycloak):** a separate `mock-cis` client is the only holder of `account.internal`, and its secret comes from `.env`, not from the export. Keycloak resolving env placeholders on import is from memory; check it.
     - **The Azure identity card:** assign the app role to the Mock CIS's managed identity.
2. **Replace the denylist with an allowlist snapshot**, about the same size (~30 lines):
   - The test lists every property path in every event schema, compares it with a checked-in list, and fails on any new path until someone adds it on purpose.
   - Set `additionalProperties: false` on every object, not only on `data`.
   - Prove it by deletion: add `start.address.city` to a schema and watch the test fail.
3. **One account check in `contracts-java`** (~15 lines plus a test):
   - Read events through one method that rejects an event whose envelope `accountid` differs from `data.accountId`. Every consumer gets the check from this one home.
   - Give `reasonText` a `maxLength` (200) and a line in events.md: clerk-written, never customer details.

## Slope

Neutral, and it improves if change 1 is taken. This is the second internal audience. Without the table there would be three hand-written copies of "who may call internal" (two yamls and architecture.md). With the table there is one. Nothing here is a patch on a concern with no home.

## Recommendation

Approve the thin event and the lookup. Fold changes 1-3 into the plan before code.

Put one question to John: does he accept the `reasonText` residual with a cap and a guideline? I recommend yes. The other options are canned text only, or one more lookup, and both cost more than this demo can carry.

## Steelman and what would change my mind

- Pragmatist's view: the identity work belongs on NIS-14 and NIS-21, not on a contract card. Partly agreed: the build does live there. But the contract is the only place every lane reads before building, so the facts and the AC lines belong here.
- I would drop the exposure point if the Account Service's Container App ingress turns out to be internal-only in Azure. The negative tests would still be required.
- I would accept committed local Keycloak secrets, labelled demo-only and never reused in Azure, if Keycloak cannot read env placeholders on import.
