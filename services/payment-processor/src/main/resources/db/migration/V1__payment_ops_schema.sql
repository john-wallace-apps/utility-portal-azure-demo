-- Schema `payment_ops` (Payment Processor). Runs as payment_svc, which owns the schema.
-- Contract: docs/contracts/database.md; the file format and reason codes: docs/contracts/payment-file.md.

-- One run per bank file. file_name is unique: a re-drop of a FINISHED file is reported as a duplicate
-- run and never processed again. A run left RUNNING by a crash is resumed under the same run_id
-- (posting stays idempotent on cis.payment's key), so every row still gets exactly one outcome.
CREATE TABLE payment_run (
    run_id           uuid PRIMARY KEY,
    file_name        text        NOT NULL UNIQUE,
    received_at      timestamptz NOT NULL,
    started_at       timestamptz,
    finished_at      timestamptz,
    status           text        NOT NULL CHECK (status IN ('RUNNING', 'POSTED', 'NEEDS_REVIEW', 'REJECTED')),
    -- File-level reason for REJECTED, e.g. BAD_HEADER (payment-file.md).
    status_reason    text,
    rows_total       integer CHECK (rows_total >= 0),
    -- Never null (the API's rowsPosted and postedAmount): 0 until rows post. Total and quarantined stay
    -- null while RUNNING and on a REJECTED file.
    rows_posted      integer        NOT NULL DEFAULT 0 CHECK (rows_posted >= 0),
    rows_quarantined integer CHECK (rows_quarantined >= 0),
    amount_posted    numeric(14, 2) NOT NULL DEFAULT 0 CHECK (amount_posted >= 0),
    -- Never-exempt class 3: no row lost without an outcome. Finished means not RUNNING, and the reverse.
    CONSTRAINT payment_run_finished CHECK ((status = 'RUNNING') = (finished_at IS NULL)),
    -- A posted run accounts for every row; NEEDS_REVIEW has at least one quarantined row, POSTED none.
    CONSTRAINT payment_run_counts CHECK (
        status NOT IN ('POSTED', 'NEEDS_REVIEW')
        OR (rows_total IS NOT NULL AND rows_quarantined IS NOT NULL
            AND rows_posted + rows_quarantined = rows_total
            AND (status = 'POSTED') = (rows_quarantined = 0))),
    CONSTRAINT payment_run_rejected_reason CHECK (status <> 'REJECTED' OR status_reason IS NOT NULL)
);

-- Rows that could not be posted, for ops review. raw is the file line as received.
CREATE TABLE quarantined_row (
    run_id      uuid    NOT NULL REFERENCES payment_run (run_id),
    row_number  integer NOT NULL CHECK (row_number > 0),
    raw         text    NOT NULL,
    account_id  text,
    amount_raw  text,
    reason_code text    NOT NULL CHECK (reason_code IN ('DUPLICATE_PAYMENT_ID', 'ACCOUNT_NOT_FOUND', 'BAD_AMOUNT',
                                                        'BAD_DATE', 'BAD_METHOD', 'BAD_ROW')),
    reason_text text    NOT NULL,
    -- Ops-only detail, e.g. the date a duplicate was first posted ("already posted Dec 3").
    detail      text,
    PRIMARY KEY (run_id, row_number)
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

-- The one cross-schema grant (ADR-005): the Mock CIS ops console reads the payment runs. Named tables
-- only, so cis_svc never sees this schema's outbox or Flyway history.
GRANT USAGE ON SCHEMA payment_ops TO cis_svc;
GRANT SELECT ON payment_run, quarantined_row TO cis_svc;
