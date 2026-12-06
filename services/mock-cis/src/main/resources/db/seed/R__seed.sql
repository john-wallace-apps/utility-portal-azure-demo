-- Seed for schema `cis`: SAMPLE DATA for Demo Utility Co. Fake names, @example.com emails, no real
-- customer. Applied only where the seed location is configured (docs/contracts/database.md, "Seed").
-- Idempotent: every insert is ON CONFLICT DO NOTHING.
--
-- PINNED VALUES (other cards read these; change them only together):
--   demo account      0000-1234-56  Jordan Rivera, 42 Elm Street, Columbus OH 43215 (SA-0001), gas
--   in NIS-7's files  0000-4410-77 (duplicate payment row), 0000-2307-15 (bad amount row)
--   absent on purpose 0000-9981-02 (NIS-7's "account not found" row)
--   demo payments     BANK-20261002-000117  58.12  paid 2026-10-01  posted 2026-10-02  PAY-20261002.csv
--                     BANK-20261103-000117  64.85  paid 2026-11-02  posted 2026-11-03  PAY-20261103.csv
--                     BANK-20261202-000117  96.20  paid 2026-12-01  posted 2026-12-02  PAY-20261202.csv
--   duplicate target  BANK-20261203-000877 120.00  0000-4410-77  paid 2026-12-02  posted 2026-12-03  PAY-20261203.csv
--   run ids           PAY-20261202.csv 00000000-0000-4000-8000-000000001202 (payment_ops seed)
--                     PAY-20261203.csv 00000000-0000-4000-8000-000000001203
--   demo balance      347.64 billed - 219.17 paid = 128.47
--   id formats        statements ST-<account id>-<YYYY-MM> (ST-0000-1234-56-2026-11); addresses SA-NNNN (SA-0001)

-- 50 accounts: the three named ones, then 47 visibly synthetic ones (0000-5004-04 ... 0000-5050-50).
INSERT INTO customer_account (id, name, given_name, email, status) VALUES
    ('0000-1234-56', 'Jordan Rivera',       'Jordan', 'j.rivera@example.com',    'ACTIVE'),
    ('0000-4410-77', 'Sample Customer 002', 'Sample', 'customer002@example.com', 'ACTIVE'),
    ('0000-2307-15', 'Sample Customer 003', 'Sample', 'customer003@example.com', 'ACTIVE')
ON CONFLICT DO NOTHING;

INSERT INTO customer_account (id, name, given_name, email, status)
SELECT format('0000-5%s-%s', lpad(i::text, 3, '0'), lpad(i::text, 2, '0')),
       format('Sample Customer %s', lpad(i::text, 3, '0')),
       'Sample',
       format('customer%s@example.com', lpad(i::text, 3, '0')),
       'ACTIVE'
FROM generate_series(4, 50) AS i
ON CONFLICT DO NOTHING;

INSERT INTO serviceable_area (postal_code, services) VALUES
    ('43215', ARRAY['GAS']), ('43054', ARRAY['GAS']), ('43023', ARRAY['GAS'])
ON CONFLICT DO NOTHING;

INSERT INTO service_address (id, account_id, line1, city, state, postal_code, service, active) VALUES
    ('SA-0001', '0000-1234-56', '42 Elm Street', 'Columbus', 'OH', '43215', 'GAS', true)
ON CONFLICT DO NOTHING;

INSERT INTO service_address (id, account_id, line1, city, state, postal_code, service, active)
SELECT format('SA-%s', lpad((a.n + 1)::text, 4, '0')), a.id,
       format('%s Sample Street', 100 + a.n), 'Columbus', 'OH',
       (ARRAY['43215', '43054', '43023'])[1 + a.n % 3], 'GAS', true
FROM (SELECT id, row_number() OVER (ORDER BY id) AS n FROM customer_account WHERE id <> '0000-1234-56') AS a
ON CONFLICT DO NOTHING;

-- Four statements per account, Aug-Nov 2026, on the design's billing periods: issued two days after
-- the period ends, due the 18th of the next month.
WITH period (statement_month, period_start, period_end, due_date) AS (VALUES
    ('2026-08', date '2026-07-30', date '2026-08-28', date '2026-09-18'),
    ('2026-09', date '2026-08-29', date '2026-09-28', date '2026-10-18'),
    ('2026-10', date '2026-09-29', date '2026-10-28', date '2026-11-18'),
    ('2026-11', date '2026-10-29', date '2026-11-26', date '2026-12-18')),
demo (statement_month, amount) AS (VALUES
    ('2026-08', 58.12), ('2026-09', 64.85), ('2026-10', 96.20), ('2026-11', 128.47))
INSERT INTO statement (id, account_id, statement_month, period_start, period_end, issued_on, amount, due_date)
SELECT format('ST-%s-%s', c.id, p.statement_month), c.id, p.statement_month, p.period_start, p.period_end,
       p.period_end + 2,
       CASE WHEN c.id = '0000-1234-56' THEN d.amount
            -- Deterministic sample amounts between 40.00 and 199.99.
            ELSE 40 + (abs(hashtext(c.id || p.statement_month)) % 16000) / 100.0 END,
       p.due_date
FROM customer_account c CROSS JOIN period p JOIN demo d USING (statement_month)
ON CONFLICT DO NOTHING;

INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name, run_id, posted_at) VALUES
    ('BANK-20261002-000117', '0000-1234-56',  58.12, '2026-10-01', 'BANK_BILL_PAY', 'PAY-20261002.csv', NULL,
     '2026-10-02 02:07:12-04'),
    ('BANK-20261103-000117', '0000-1234-56',  64.85, '2026-11-02', 'BANK_BILL_PAY', 'PAY-20261103.csv', NULL,
     '2026-11-03 02:06:55-05'),
    ('BANK-20261202-000117', '0000-1234-56',  96.20, '2026-12-01', 'BANK_BILL_PAY', 'PAY-20261202.csv',
     '00000000-0000-4000-8000-000000001202', '2026-12-02 02:06:41-05'),
    ('BANK-20261203-000877', '0000-4410-77', 120.00, '2026-12-02', 'BANK_BILL_PAY', 'PAY-20261203.csv',
     '00000000-0000-4000-8000-000000001203', '2026-12-03 02:05:38-05')
ON CONFLICT DO NOTHING;

-- SR-10311, the demo's completed start request (the Overview feed's "Confirmed by billing system").
INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at, decided_at,
                       decided_by, cis_order_number)
VALUES ('SR-10311', '0000-1234-56', 'START',
        '{"requestId": "SR-10311", "accountId": "0000-1234-56", "type": "START",
          "start": {"address": {"line1": "42 Elm Street", "city": "Columbus", "state": "OH", "postalCode": "43215"},
                    "date": "2026-11-20"},
          "meterAccess": {"phone": "(614) 555-0142", "notes": "Side gate, meter on the left"},
          "notifyEmail": true, "submittedAt": "2026-11-15T14:02:10Z"}',
        '2026-11-15 09:02:10-05', 'CONFIRMED', '2026-11-15 09:02:31-05', '2026-11-15 09:12:04-05', 'AUTO',
        'CIS-771093')
-- NIS-37: the payload gained meterAccess (account-api's WorkItem.details is a NewStartRequest), so a
-- database seeded earlier gets it too.
ON CONFLICT (request_id) DO UPDATE SET payload = EXCLUDED.payload;

-- The clerk confirms live in the demo, so auto-confirm starts off; its delay is ADR-007's 10 s.
INSERT INTO ops_setting (key, value) VALUES
    ('auto_confirm', 'false'), ('auto_confirm_delay_seconds', '10')
ON CONFLICT DO NOTHING;
