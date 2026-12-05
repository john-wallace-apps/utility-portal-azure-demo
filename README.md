# utility-portal-azure-demo

A thin, working slice of a utility customer self-service platform on Azure: a React + MUI portal, Java
Spring Boot services, event-driven integration with a (mock) legacy billing system, and a nightly
SFTP payment-file pipeline. Built in four days as interview prep. **"Demo Utility Co." is invented;
all data is sample data.**

- What and why: [`docs/product/prd.md`](docs/product/prd.md)
- How: [`docs/architecture/architecture.md`](docs/architecture/architecture.md) and the
  [ADRs](docs/adrs/README.md)
- Starting work on it: [`docs/implementation-handoff.md`](docs/implementation-handoff.md)

## Run it locally

Setup instructions land with the scaffold card (NIS-2): `docker compose up`, then the portal at the
URL it prints.

## Quality bar for this sprint

Every change goes through a PR with an independent review, GitHub Actions CI, CodeQL, Dependabot and
secret scanning with push protection. Tests follow a risk flag (auth, payments, customer data are
tested first and hardest); the usual 80% coverage target is relaxed for the four-day build.
