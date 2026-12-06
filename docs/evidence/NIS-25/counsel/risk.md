# NIS-25 counsel: Risk steward (2026-12-06 00:20 EST)

Plan read at 9931083. I used the Investigator's corrections as facts: the subscription is Pay-As-You-Go with the spending limit off, `rg-upd-dev` already exists, and azd is installed. Azure pricing and behaviour are my own estimates, unchecked (no docs from here).

## Read

The plan handles the never-exempt class well where it counts:
- Send rights per hub come from `topics.json`.
- Event Hubs and Service Bus run with local auth off; Storage has shared-key access off.
- No secret appears in outputs or app settings.
- The guards are proven by deletion.
- account-service `/internal/**` keeps its audience and role guards whatever the ingress (`InternalAndMeTest`, `SecurityTest`). So external ingress on account-service and on Mock CIS (option a) loses defence in depth but opens no bypass. I accept it.

The harm that cannot be undone sits elsewhere: in **what `azd down` deletes**, in **money**, and in **secrets that azd generates per checkout**. I walk each failure below.

## Findings (ranked)

1. **`azd down --purge` deletes the tunnel fallback (irreversible before Monday). FIX in this card.**
   - How it happens: the implementer runs `azd env new dev`, the obvious name. `rg-upd-<env>` then becomes `rg-upd-dev`. `azd provision` deploys into NIS-33's resource group. AC #1's proven `azd down --purge` then deletes the whole group, and NIS-33's Service Bus namespace with it. ADR-006's fallback needs that namespace until 2026-12-09.
   - Fix (about 1 line): give the azd group a prefix no env name can collide with, e.g. `rg-upd-app-<env>`. A naming rule written in the plan is weaker, because the obvious name is the bad one.
   - Test: assert in `test-arm.sh` that the group name is not `rg-upd-dev`.

2. **The module split silently turns SAS off on the dev namespace. FIX in this card.**
   - How it happens: `disableLocalAuth` becomes its own parameter, defaulting to true. `dev-servicebus.bicep` passes queueRules and relies on SAS (Investigator row 14). The next `servicebus-dev.sh up` (a re-run, or NIS-17 adding its Listen rule) deploys `disableLocalAuth: true`. The fallback worker's connection strings then stop authenticating, and nothing in CI notices.
   - Fix (1 line plus 1 grep): pass `disableLocalAuth: false` explicitly in `dev-servicebus.bicep`, and assert it in `test-servicebus.sh`.

3. **Spend: the premise behind John's "ok" is wrong. Back to John before the first provision.**
   - He agreed to "the free trial credit". The subscription is Pay-As-You-Go with no spending limit, and whether any credit remains is unknown. A budget only sends email: it lags by about a day and never stops spend.
   - My estimate (a guess, unchecked) of the always-on parts:
     - Event Hubs Standard: about $22 a month
     - Service Bus Standard: about $10
     - Postgres B1ms with 32 GB: about $17
     - ACR Basic: about $5
     - three Container Apps at min 1 replica: about $15 to $100, depending on idle versus active billing
   - That is roughly $2 to $5 a day, so $25 in one to two weeks. Not ruinous, but it is a gated step whose premise was false.
   - Also: a budget scoped to the resource group cannot see the existing `AccountSystem` VM, which may already be using the credit.
   - Ask John with the real numbers. Write a teardown date in the plan (after the demo, 2026-12-09 or 12-10), and add the architecture's "Postgres stopped when idle" row. Do not add more alert machinery.

4. **Secrets generated per checkout drift, so services lose their database login. FIX in this card (plan text, plus where azd runs).**
   - How it happens: azd keeps the generated `@secure` passwords in `.azure/<env>/` inside the worktree. That directory is gitignored, so `git worktree remove` deletes it.
   - The next `azd provision` from any other checkout (NIS-28, NIS-30, a fresh agent) generates new passwords. Bicep writes them over the Key Vault secrets and resets the Postgres admin password.
   - The service roles NIS-34 created still hold the old passwords. The services then fail login, and the Mock CIS crash-loops at the worst time. You also lose the ability to run `azd down` from the azd env.
   - Fix (choose one):
     - Keep the azd env in one durable home: run azd from the root checkout. `.azure/` is ignored there, and this needs a line in the knowledge base.
     - Or write the service passwords to Key Vault only when they are absent (NIS-34 then reads Key Vault as the one home).
   - Not a leak: `.azure/` is ignored at the root, and I checked `.gitignore`. It is a "lost without outcome" failure for credentials.

5. **CI already fails on the obvious Log Analytics wiring. Note for the build.**
   - The usual `appLogsConfiguration` for a Container Apps environment needs `listKeys().primarySharedKey`. `test-servicebus.sh` 1a fails CI on any `listKeys` under `infra/` (CI step at `ci.yml:77`), and the plan says "no listKeys".
   - Use destination `azure-monitor` plus a diagnostic setting to the workspace: no key, and the test stays true.

6. **Class 4 seam: email bodies in Log Analytics. Send a note to NIS-18 (worker), not code here.**
   - Architecture §4 says that on Azure email is "logged by the worker". This card creates the place logs are kept.
   - If the worker logs the recipient address or the rendered body, customer emails and names land in Log Analytics, and they stay there for the retention period.
   - The note to NIS-18: log the email command's id and template, never the address or the body, with a log-safety test like account-service's `LogSafetyTest`.

7. **Evidence files are committed. One line under "For the implementer".**
   - Never paste into `docs/evidence/`, the card or the journal: `azd env get-values`, `.azure/` contents, `az deployment ... show` with parameters, or the budget's contact email.
   - Redact the subscription id, as the Investigator did.

## Ceremony I would not add

- No extra approval step: John's gate on provisioning already exists.
- No private endpoints or VNet: NOT DOING prices them correctly for sample data.
- No purge protection on Key Vault.
- No second budget.
- The processor job's retry on any non-zero exit is safe. Run ids come from the file's name and bytes, and the CIS treats a resend as DUPLICATE (README "Rules it keeps"). So a retry after an OOM kill or a timeout cannot post twice, and nothing more is needed there.

## Smallest right version

The plan as written, plus fixes 1, 2, 4 and 5: about 10 lines of Bicep and test, plus two plan sentences. Then the corrected spend question to John (3), and notes to NIS-18 (6) and the implementer (7). The size band does not change.

**Slope:** fine. The card mostly derives things (topic rights from `topics.json`) rather than copying them. The one copied concern, per-service environment settings, is already priced.

**What would change my mind:**
- On 1: azd refusing to provision into an existing resource group it did not create (it does not, as far as I know).
- On 4: NIS-34 choosing Entra (managed identity) logins for Postgres, which removes the service passwords entirely. That is the better end state if NIS-34 can take it.
