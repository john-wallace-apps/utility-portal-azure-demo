-- NIS-37: payment_run refuses what the API's PaymentRun calls impossible (database.md, `payment_ops`).
-- Every check matches what PaymentRunService writes.

-- startedAt is required: the processor sets it when it creates the run.
ALTER TABLE payment_run ALTER COLUMN started_at SET NOT NULL;

-- statusReason is [BAD_HEADER, null], set exactly when REJECTED (payment-file.md's one file-level reason).
ALTER TABLE payment_run DROP CONSTRAINT payment_run_rejected_reason;
ALTER TABLE payment_run
    ADD CONSTRAINT payment_run_status_reason CHECK (
        (status = 'REJECTED') = (status_reason IS NOT NULL) AND status_reason IN ('BAD_HEADER'));

-- Never-exempt class 3: the run total must hold every row the CIS may post. A row is up to
-- numeric(12,2) (cis.payment.amount); (14,2) overflowed at about 100 maximum-size rows AFTER the CIS had
-- posted them, leaving the run RUNNING on every retry. (18,2) holds a million such rows.
ALTER TABLE payment_run ALTER COLUMN amount_posted TYPE numeric(18, 2);

-- The row reason texts live in payment-file.md (the one home) and the portal's display map; the API
-- serves reasonCode only, and nothing read this copy (John, 2026-12-06: drop it). An older processor
-- image still inserts it and fails its quarantine step, leaving the run RUNNING; re-running the file on
-- the current image finishes it (posting is idempotent).
ALTER TABLE quarantined_row DROP COLUMN reason_text;
