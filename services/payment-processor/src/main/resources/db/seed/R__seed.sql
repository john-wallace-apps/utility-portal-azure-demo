-- Seed for schema `payment_ops`: SAMPLE DATA, the run history on the design's ops screen (John,
-- 2026-12-05). The demo then drops PAY-20261204.csv live. Re-dropping a file below is a duplicate run
-- (file_name is unique), never a second posting. Run ids are pinned in mock-cis's seed header.
-- Idempotent: ON CONFLICT DO NOTHING.
INSERT INTO payment_run (run_id, file_name, received_at, started_at, finished_at, status, status_reason,
                         rows_total, rows_posted, rows_quarantined, amount_posted) VALUES
    ('00000000-0000-4000-8000-000000001201', 'PAY-20261201.csv', '2026-12-01 02:09:02-05',
     '2026-12-01 02:09:03-05', '2026-12-01 02:09:03-05', 'REJECTED', 'BAD_HEADER', NULL, 0, NULL, 0),
    ('00000000-0000-4000-8000-000000001202', 'PAY-20261202.csv', '2026-12-02 02:06:00-05',
     '2026-12-02 02:06:01-05', '2026-12-02 02:06:44-05', 'POSTED', NULL, 1977, 1977, 0, 183412.55),
    ('00000000-0000-4000-8000-000000001203', 'PAY-20261203.csv', '2026-12-03 02:05:00-05',
     '2026-12-03 02:05:01-05', '2026-12-03 02:05:39-05', 'POSTED', NULL, 1611, 1611, 0, 149870.30)
ON CONFLICT DO NOTHING;
