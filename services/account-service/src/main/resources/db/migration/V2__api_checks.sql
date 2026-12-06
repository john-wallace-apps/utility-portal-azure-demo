-- NIS-37: the database refuses what account-api.openapi.yaml calls impossible (database.md, `account`).
-- Every check matches what the service already writes; the API enum is the source of each list.

-- correlationId is the request's 32-hex trace id (the API's ^[0-9a-f]{32}$; Trace.idFrom). A row stored
-- before this check (the old seed value) is rewritten to md5 of itself, which is 32 hex, so a database
-- seeded earlier still migrates; the seed then sets SR-10311's own value.
UPDATE service_request SET correlation_id = md5(correlation_id) WHERE correlation_id !~ '^[0-9a-f]{32}$';
ALTER TABLE service_request
    ADD CONSTRAINT service_request_correlation_id CHECK (correlation_id ~ '^[0-9a-f]{32}$'),
    -- The API's RejectReasonCode.
    ADD CONSTRAINT service_request_reject_reason_code CHECK (
        reject_reason_code IN ('ADDRESS_NOT_SERVICEABLE', 'DATE_UNAVAILABLE', 'ACCOUNT_ISSUE', 'OTHER'));

-- A PAYMENT feed row also needs its file_name (the API's PaymentActivity.fileName is required).
ALTER TABLE activity DROP CONSTRAINT activity_shape;
ALTER TABLE activity ADD CONSTRAINT activity_shape CHECK (
    (kind = 'REQUEST' AND request_id IS NOT NULL AND request_type IS NOT NULL AND request_status IS NOT NULL)
 OR (kind = 'PAYMENT' AND payment_id IS NOT NULL AND amount IS NOT NULL AND file_name IS NOT NULL)
 OR (kind = 'BILL'    AND statement_id IS NOT NULL AND amount IS NOT NULL AND statement_month IS NOT NULL));
