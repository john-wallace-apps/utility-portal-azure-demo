-- Seed for schema `account`: SAMPLE DATA, the demo customer's Overview feed before the live demo.
-- Account ids here must exist in mock-cis's seed (tested). No SR-10482: the demo creates it live, and
-- service_request_number starts at 10482 so it gets the design's id. Idempotent: ON CONFLICT DO NOTHING.
INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                             created_at, updated_at)
VALUES ('SR-10311', '0000-1234-56', 'START', 'CONFIRMED',
        '{"type": "START",
          "start": {"address": {"line1": "42 Elm Street", "city": "Columbus", "state": "OH", "postalCode": "43215"},
                    "date": "2026-11-20"},
          "notifyEmail": true}',
        'corr-2b81d0e4-5c1a', 'seed-sr-10311', '2026-11-15 09:02:10-05', '2026-11-15 09:12:30-05')
ON CONFLICT DO NOTHING;

INSERT INTO service_request_step (request_id, step, at) VALUES
    ('SR-10311', 'SUBMITTED',       '2026-11-15 09:02:10-05'),
    ('SR-10311', 'CHECKED',         '2026-11-15 09:02:11-05'),
    ('SR-10311', 'SENT_TO_BILLING', '2026-11-15 09:02:31-05'),
    ('SR-10311', 'CONFIRMED',       '2026-11-15 09:12:30-05')
ON CONFLICT DO NOTHING;

INSERT INTO activity (account_id, kind, request_id, request_type, request_status, payment_id, statement_id,
                      amount, file_name, statement_month, occurred_at) VALUES
    ('0000-1234-56', 'REQUEST', 'SR-10311', 'START', 'CONFIRMED', NULL, NULL, NULL, NULL, NULL,
     '2026-11-15 09:12:30-05'),
    ('0000-1234-56', 'BILL', NULL, NULL, NULL, NULL, 'ST-0000-1234-56-2026-11', 128.47, NULL, '2026-11',
     '2026-11-28 06:00:00-05'),
    ('0000-1234-56', 'PAYMENT', NULL, NULL, NULL, 'BANK-20261202-000117', NULL, 96.20, 'PAY-20261202.csv', NULL,
     '2026-12-02 02:06:41-05')
ON CONFLICT DO NOTHING;
