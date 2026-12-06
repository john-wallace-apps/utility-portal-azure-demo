-- NIS-37: work_item refuses what account-api.openapi.yaml's WorkItem calls impossible (database.md, `cis`).
-- Every check matches what the work queue writes (confirm sets the order number; reject sets code and text).
ALTER TABLE work_item
    -- The API's RejectReasonCode.
    ADD CONSTRAINT work_item_reason_code CHECK (
        reason_code IN ('ADDRESS_NOT_SERVICEABLE', 'DATE_UNAVAILABLE', 'ACCOUNT_ISSUE', 'OTHER')),
    -- The API's rejection {reasonCode, reasonText}: both set exactly when REJECTED.
    ADD CONSTRAINT work_item_rejection CHECK (
        (status = 'REJECTED') = (reason_code IS NOT NULL) AND (reason_code IS NULL) = (reason_text IS NULL)),
    -- cisOrderNumber: set exactly when CONFIRMED.
    ADD CONSTRAINT work_item_order_number CHECK ((status = 'CONFIRMED') = (cis_order_number IS NOT NULL));
