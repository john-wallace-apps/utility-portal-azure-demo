# ADR-005: One Postgres server, one schema and one database user per service

**Status:** Accepted (John, 2026-12-05)

## Context

The Account Service, Mock CIS and Payment Processor each need durable state. Separate servers cost money and time; one shared schema couples the services.

## Decision

Use **PostgreSQL 16** locally and **Azure Database for PostgreSQL Flexible Server (Burstable)** in Azure. One server; schemas `account`, `cis`, `payment_ops`; each service connects as its own user with rights on its own schema only. Migrations with **Flyway**, one migration folder per owning service. The one cross-schema grant: the Mock CIS user may **read** `payment_ops` for the ops payment-runs screen.

## Consequences

- Ownership is enforced by grants, not by convention, so a service cannot quietly write another's tables.
- The Payment Processor posts payments through the Mock CIS batch API, not into `cis` directly: that is how a vendor integration would reach a real CIS.
- Splitting into separate servers later is a configuration change per service.
