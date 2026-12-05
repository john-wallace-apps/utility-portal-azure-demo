-- Schema `cis` (Mock CIS, the billing system of record). Runs as cis_svc, which owns the schema.
-- Contract: docs/contracts/database.md.

-- The ONLY table holding customer names and emails (never-exempt class 4). Never logged.
CREATE TABLE customer_account (
    id     text PRIMARY KEY CHECK (id ~ '^[0-9]{4}-[0-9]{4}-[0-9]{2}$'),
    name       text NOT NULL,
    -- The greeting name ("Good morning, Jordan"; the contact API's givenName): stored, never derived.
    given_name text NOT NULL,
    email      text NOT NULL,
    status text NOT NULL CHECK (status IN ('ACTIVE', 'CLOSED'))
);

-- Service addresses: customer data, never logged.
CREATE TABLE service_address (
    id          text PRIMARY KEY,
    account_id  text    NOT NULL REFERENCES customer_account (id),
    line1       text    NOT NULL,
    line2       text,
    city        text    NOT NULL,
    state       char(2) NOT NULL,
    postal_code text    NOT NULL,
    service     text    NOT NULL CHECK (service IN ('GAS')),
    active      boolean NOT NULL
);
CREATE INDEX service_address_account ON service_address (account_id);

-- Drives the address check: which services we offer in a postal code.
CREATE TABLE serviceable_area (
    postal_code text PRIMARY KEY,
    services    text[] NOT NULL
);

CREATE TABLE statement (
    id              text PRIMARY KEY,
    account_id      text           NOT NULL REFERENCES customer_account (id),
    statement_month char(7)        NOT NULL CHECK (statement_month ~ '^[0-9]{4}-[0-9]{2}$'),
    period_start    date           NOT NULL,
    period_end      date           NOT NULL CHECK (period_end >= period_start),
    issued_on       date           NOT NULL,
    amount          numeric(12, 2) NOT NULL CHECK (amount >= 0),
    due_date        date           NOT NULL,
    CONSTRAINT statement_one_per_month UNIQUE (account_id, statement_month)
);

-- The payment ledger. Balance (amount due) = sum of statement amounts - sum of posted payment amounts,
-- per account (a running ledger; John, 2026-12-05).
CREATE TABLE payment (
    -- The bank's id. THE guard against double posting (never-exempt class 3): a payment id posts once.
    payment_id text PRIMARY KEY CHECK (payment_id ~ '^[A-Z0-9-]{6,40}$'),
    account_id text           NOT NULL REFERENCES customer_account (id),
    amount     numeric(12, 2) NOT NULL CHECK (amount > 0),
    paid_on    date           NOT NULL,
    method     text           NOT NULL CHECK (method IN ('BANK_BILL_PAY', 'ACH', 'LOCKBOX')),
    file_name  text           NOT NULL,
    -- payment_ops.payment_run.run_id; no FK across schemas (each service owns its schema).
    run_id     uuid,
    -- The API's postedOn is (posted_at AT TIME ZONE 'America/New_York')::date: the business day the
    -- file was processed, not paid_on.
    posted_at  timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX payment_account ON payment (account_id, posted_at DESC);

-- The confirmation queue (ADR-007): one item per service request.
CREATE TABLE work_item (
    request_id  text PRIMARY KEY,
    account_id  text        NOT NULL,
    type        text        NOT NULL CHECK (type IN ('START', 'STOP', 'MOVE')),
    -- The request as received (addresses, phone): never logged.
    payload     jsonb       NOT NULL,
    -- When the customer submitted it (the event's submittedAt); received_at is when the CIS consumed it.
    submitted_at timestamptz NOT NULL,
    status      text        NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
    received_at timestamptz NOT NULL,
    decided_at  timestamptz,
    -- Who decided (the API's decidedBy): AUTO or CLERK, never a name or user id.
    decided_by  text CHECK (decided_by IN ('AUTO', 'CLERK')),
    -- The CIS order created on confirmation (cisOrderNumber, e.g. CIS-778201).
    cis_order_number text,
    reason_code text,
    reason_text text,
    CONSTRAINT work_item_decided CHECK ((status = 'PENDING') = (decided_at IS NULL) AND (status = 'PENDING') = (decided_by IS NULL))
);
CREATE INDEX work_item_pending ON work_item (received_at) WHERE status = 'PENDING';

-- Ops switches: auto_confirm, auto_confirm_delay_seconds.
CREATE TABLE ops_setting (
    key   text PRIMARY KEY,
    value text NOT NULL
);

CREATE TABLE outbox (
    id           uuid PRIMARY KEY,
    topic        text        NOT NULL,
    key          text        NOT NULL,
    payload      jsonb       NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);
CREATE INDEX outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;

CREATE TABLE processed_event (
    consumer     text        NOT NULL,
    event_id     uuid        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (consumer, event_id)
);
