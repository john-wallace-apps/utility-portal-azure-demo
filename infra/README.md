# infra: the Azure environment (NIS-25)

`azd provision` creates everything in `rg-upd-app-<env>` (env `demo`). How each workload signs in to each resource is ADR-009; the guards are `infra/tests/test-arm.sh` (CI, tools job).

## Run it

- Run azd from **one** checkout and write which on NIS-25. Its `.azure/<env>/` holds the env (gitignored). Never paste `azd env get-values`, `.azure/*`, deployment parameters, the budget email or the subscription id into a card, the journal or evidence. Never run with `--debug`: it logs secure parameter values.
- First time in a checkout: `azd config set auth.useAzCliAuth true`, `azd env new demo --location eastus2`, then `azd env set BUDGET_EMAIL <address>` and `azd env set AZURE_PRINCIPAL_ID $(az ad signed-in-user show --query id -o tsv)`.
- **Before any retry, or from a new checkout:** `azd env refresh` (or `azd env set AZURE_KEY_VAULT_NAME <vault>`). Without the vault name, `secretOrRandomPassword` generates NEW database passwords and overwrites Key Vault. After NIS-34 the logins would then no longer match, until its bootstrap runs again (review F7).
- A first provision can fail if a role assignment has not propagated yet (an app can't read its secret or pull its image). Run `azd env refresh` first, then `azd provision` again (review F8).
- **The payment job's image** is the azd env value `PAYMENT_PROCESSOR_IMAGE` (NIS-28 writes it). Empty means a placeholder that exits 0 and posts nothing, so check it before any provision once the real image exists: `azd env get-value PAYMENT_PROCESSOR_IMAGE`.
- `azd down --purge` removes the group and purges the vault. The subscription budget `upd-demo-budget-subscription` stays, on purpose.

## Check what answered (not "the deployment was green")

- `az resource list -g rg-upd-app-demo -o table`
- Role assignments per hub: `az role assignment list --scope <hub id>`, compared with `contracts/events/topics.json`.
- Replica restarts, not just "Running": `az containerapp replica list -n <app> -g rg-upd-app-demo`.
- From inside the environment, check whether `http://mock-cis` answers or redirects to HTTPS (review F5): `az containerapp exec -n account-service -g rg-upd-app-demo --command "curl -si http://mock-cis"`. This needs the real image (curl), so it is NIS-30's.
