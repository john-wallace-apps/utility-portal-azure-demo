-- Schema `account` (Account Service). Runs as account_svc, which owns the schema (local/postgres/bootstrap.sql).
-- Contract: docs/contracts/database.md. Enums here equal the Account API's (contracts/account-api.openapi.yaml).

-- Request ids are SR-#####; the sequence starts at 10482 so the demo's live move gets the design's id
-- (the seed's completed SR-10311 is below it).
CREATE SEQUENCE service_request_number START WITH 10482;

CREATE TABLE service_request (
    id              text PRIMARY KEY CHECK (id ~ '^SR-[0-9]{5,}$'),
    account_id      text        NOT NULL CHECK (account_id ~ '^[0-9]{4}-[0-9]{4}-[0-9]{2}$'),
    type            text        NOT NULL CHECK (type IN ('START', 'STOP', 'MOVE')),
    status          text        NOT NULL CHECK (status IN ('SUBMITTED', 'CHECKED', 'SENT_TO_BILLING', 'CONFIRMED', 'REJECTED')),
    -- The request body as submitted. Holds addresses and a phone number: never logged.
    payload         jsonb       NOT NULL,
    correlation_id  text        NOT NULL,
    idempotency_key text        NOT NULL,
    reject_reason_code text,
    reject_reason_text text,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    -- The API's rejection {reasonCode, reasonText}: both set exactly when REJECTED (its `at` is the step's).
    CONSTRAINT service_request_rejection CHECK (
        (status = 'REJECTED') = (reject_reason_code IS NOT NULL)
        AND (reject_reason_code IS NULL) = (reject_reason_text IS NULL)),
    -- A retried submit with the same key finds the first request instead of creating a second one.
    CONSTRAINT service_request_idempotency UNIQUE (account_id, idempotency_key)
);
CREATE INDEX service_request_account ON service_request (account_id, created_at DESC);

-- The Status timeline: one row per step reached.
CREATE TABLE service_request_step (
    request_id text        NOT NULL REFERENCES service_request (id),
    step       text        NOT NULL CHECK (step IN ('SUBMITTED', 'CHECKED', 'SENT_TO_BILLING', 'CONFIRMED', 'REJECTED')),
    at         timestamptz NOT NULL,
    CONSTRAINT service_request_step_once UNIQUE (request_id, step)
);

-- The Overview feed, as data (NIS-4 D4): the portal owns every display string.
-- Which columns are set depends on kind: REQUEST -> request_*; PAYMENT -> payment_id, amount, file_name;
-- BILL -> statement_id, amount, statement_month.
CREATE TABLE activity (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id      text        NOT NULL,
    kind            text        NOT NULL CHECK (kind IN ('REQUEST', 'PAYMENT', 'BILL')),
    request_id      text,
    request_type    text CHECK (request_type IN ('START', 'STOP', 'MOVE')),
    request_status  text CHECK (request_status IN ('SUBMITTED', 'CHECKED', 'SENT_TO_BILLING', 'CONFIRMED', 'REJECTED')),
    payment_id      text,
    statement_id    text,
    amount          numeric(12, 2),
    file_name       text,
    statement_month char(7) CHECK (statement_month ~ '^[0-9]{4}-[0-9]{2}$'),
    occurred_at     timestamptz NOT NULL,
    CONSTRAINT activity_shape CHECK (
        (kind = 'REQUEST' AND request_id IS NOT NULL AND request_type IS NOT NULL AND request_status IS NOT NULL)
     OR (kind = 'PAYMENT' AND payment_id IS NOT NULL AND amount IS NOT NULL)
     OR (kind = 'BILL'    AND statement_id IS NOT NULL AND amount IS NOT NULL AND statement_month IS NOT NULL)),
    -- One feed row per business object: a projection updated in place, never appended twice.
    CONSTRAINT activity_one_per_object UNIQUE NULLS NOT DISTINCT (account_id, kind, request_id, payment_id, statement_id)
);
CREATE INDEX activity_feed ON activity (account_id, occurred_at DESC);

-- Transactional outbox: written in the same transaction as the change; the relay publishes rows
-- where published_at is null. id is the CloudEvents id.
CREATE TABLE outbox (
    id           uuid PRIMARY KEY,
    topic        text        NOT NULL,
    key          text        NOT NULL,
    payload      jsonb       NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);
CREATE INDEX outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;

-- Consumer de-duplication: an event id is applied once per consumer.
CREATE TABLE processed_event (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (consumer, event_id)
);
