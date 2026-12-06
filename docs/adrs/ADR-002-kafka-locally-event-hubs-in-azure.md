# ADR-002: Kafka locally, Event Hubs' Kafka endpoint in Azure, one Spring Kafka codebase

**Status:** Accepted (John, 2026-12-05); sign-in amended by ADR-009 (Event Hubs takes Entra only: Spring Kafka plus one Azure OAuth library)

## Context

The posting asks for Kafka and event-driven architecture on Azure. Managed Kafka on Azure means Confluent Cloud (overkill for four days) or Event Hubs, which speaks the Kafka protocol.

## Decision

Use **Apache Kafka (KRaft) in Docker locally** and **Event Hubs Standard's Kafka endpoint in Azure**. Services use Spring Kafka only; the bootstrap server and SASL settings come from configuration. Topics: `service-requests`, `service-request-results`, `payments`. Partition key: the request id or the account id, so events for one account stay in order.

## Consequences

- One codebase, two brokers: a strong demo point ("the same code runs against Kafka and Event Hubs").
- Event Hubs Standard supports the producer and consumer APIs we use; not Kafka Streams-heavy features or log compaction. We use neither.
- The Event Hubs emulator also speaks Kafka but only producer/consumer APIs; local Kafka is closer to what vendors run.
- Event Hubs costs a few dollars a day while it exists; it is created on Monday and torn down with `azd down`.
