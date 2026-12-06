# ADR-009: In Azure, data planes take Entra sign-in only, with roles per resource

**Status:** Accepted (John, 2026-12-06, NIS-25: "2. yes, 3. yes, 4. yes")

## Context

NIS-25 (Azure infrastructure) found that "how service X signs in to dependency Y in Azure" was decided
in four or more places across five cards: NIS-14 counsel (Send per topic), NIS-20 (blob by managed
identity), NIS-26 (Entra, token source open), NIS-34 (Postgres, managed identity or password open), and
the "internal ingress only" notes on NIS-16, NIS-17 and NIS-27. The Bicep has to code to one answer, and
so do the services.

The hard constraint is never-exempt class 2/4: only payment-processor may send on `payments`, only
account-service on `service-requests`, only mock-cis on `service-request-results`. Event Hubs shared
access keys cannot express that for Kafka clients. One Kafka password carries one key, and a consumer of
two hubs that also writes their dead-letter topics would need a namespace-wide key, which can send
anywhere.

## Decision

The table below is the one home; architecture.md §4 points here.

| Workload to dependency | How it signs in (Azure) | Rights |
|---|---|---|
| any service to **Event Hubs** (Kafka endpoint) | Entra, Kafka SASL OAUTHBEARER from the workload's user-assigned managed identity (`AZURE_CLIENT_ID`); local auth off | Derived from `contracts/events/topics.json`: producer gets Data Sender on its hub; each consumer gets Data Receiver on the hub and Data Sender on `<hub>.dlt`. Never at namespace scope. |
| notification-worker to **Service Bus** `email-outbound` | Entra, managed identity; local auth off | Data Sender and Data Receiver on the queue only |
| payment-processor to **Blob** | Entra, managed identity; shared key off | Blob Data Contributor on `payments-inbox` and `payments-archive` only |
| any service to **Postgres** | Password, its own login (`account_svc`, `cis_svc`, `payment_svc`), from a Key Vault secret reference. Never the admin (ADR-005). | NIS-34's bootstrap sets each login's password from Key Vault on every run |
| any workload to **Key Vault** | Entra, managed identity | Secrets User on its own secret only |
| any workload to **ACR** | Entra, managed identity; admin user off | AcrPull |
| any workload to **Application Insights** | `APPLICATIONINSIGHTS_CONNECTION_STRING` as a plain setting: the one named exemption to "no connection strings in app settings". It is an ingestion key, not a credential (Microsoft documents it as non-secret), and its name is outside `test-arm.sh`'s PASSWORD/SECRET/KEY check. | write telemetry only |
| caller to **account-service / mock-cis HTTP** | Entra JWT (NIS-26), validated by each service itself | Audience and role per architecture §5 |

- **Kafka:** the Azure OAuth callback is added once, in `services/messaging` (NIS-60). Its settings come
  from env, so the local stack (plain Kafka, no SASL) is unchanged. This amends ADR-002's "Spring Kafka
  only": Spring Kafka plus one Azure sign-in library.
- **Ingress:** account-service and mock-cis have external ingress in Azure. API Management Consumption
  has no virtual network, so it cannot reach internal-only apps. APIM therefore is one layer, and it can
  be bypassed. The guard on `/internal/**` and `/api/**` is each service's own token check (issuer,
  audience, role), which both services already test. NIS-26 sets "assignment required" on the internal
  audiences.
- **Postgres stays on passwords for the demo.** Entra sign-in for Postgres would need a JDBC
  authentication plugin in every service. Passwords from Key Vault need no service code change.

## Consequences

- Never-exempt 2/4 holds on Azure by construction, and `infra/tests/test-arm.sh` checks it: Send only
  producer to hub and consumer to DLT, each grant scoped to one hub.
- No connection string or key exists for Event Hubs, Service Bus or Storage. There is nothing to leak.
- NIS-60 is on the Monday critical path. If it slips, nothing reaches Event Hubs on Azure, and the
  6 PM decision (ADR-006) falls to the tunnel.
- The public FQDNs of account-service and mock-cis are an attack surface beyond APIM. That is
  acceptable for sample data: each service validates every token itself, and actuator exposes only
  `health`. A production build would put APIM (a v2 or Premium tier) and the apps on a virtual network.
- Postgres, Event Hubs, Service Bus and Storage take public network traffic, gated by Entra RBAC or
  strong passwords and TLS. Private endpoints are a recorded gap (NIS-25 NOT DOING).
- Postgres passwords live in two places, Key Vault and the server. Re-provisioning reuses them (azd
  `secretOrRandomPassword` reads Key Vault first), and NIS-34 resets the logins from Key Vault.
