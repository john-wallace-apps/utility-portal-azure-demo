#!/usr/bin/env node
// Writes the payment-file samples of docs/contracts/payment-file.md ("Sample files"), byte-identical on
// every run (a fixed-seed PRNG, `\n` line endings). Sample data for Demo Utility Co.: ids and amounts only.
//
//   node local/sample-files/generate.mjs   writes the three files next to this script
//
// The account ids and the duplicated payment below are COPIES of the seed (docs/contracts/database.md,
// "Seed data"). services/db-schema-tests SampleFilesTest checks every sample against the seeded
// database, so a copy that drifts fails CI with the mismatch; change the seed and these together.
import { writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const HEADER = 'payment_id,account_id,amount,paid_on,method';
const DEMO_ACCOUNT = '0000-1234-56';
// The seed's 50 accounts: the three named ones, then 0000-5004-04 ... 0000-5050-50 (mock-cis R__seed.sql).
const NAMED = [DEMO_ACCOUNT, '0000-4410-77', '0000-2307-15'];
const SYNTHETIC = Array.from({ length: 47 }, (_, k) => {
  const i = k + 4;
  return `0000-5${String(i).padStart(3, '0')}-${String(i).padStart(2, '0')}`;
});
// Good rows never pay the demo account by accident: its one payment is placed on purpose (row 117).
const PAYERS = [...NAMED, ...SYNTHETIC].filter((a) => a !== DEMO_ACCOUNT);

// PAY-20261204.csv: the live demo drop. Rows and total match the account-api ops examples
// (getPaymentRuns, getQuarantinedRows): 1,845 rows, bad rows at 212, 877 and 1503, 1,842 post for 171306.18.
const DEMO_FILE = {
  name: 'PAY-20261204.csv',
  date: '20261204',
  rows: 1845,
  postedCents: 17130618,
  fixed: {
    117: { account: DEMO_ACCOUNT, amount: '128.47', paidOn: '2026-12-03', method: 'BANK_BILL_PAY', good: true },
    212: { account: '0000-9981-02', amount: '54.10', paidOn: '2026-12-03', method: 'BANK_BILL_PAY' }, // ACCOUNT_NOT_FOUND: absent from the seed
    877: { id: 'BANK-20261203-000877', account: '0000-4410-77', amount: '120.00', paidOn: '2026-12-02', method: 'BANK_BILL_PAY' }, // DUPLICATE_PAYMENT_ID: seeded, posted 2026-12-03
    1503: { account: '0000-2307-15', amount: '12O.50', paidOn: '2026-12-03', method: 'BANK_BILL_PAY' }, // BAD_AMOUNT: a letter O
  },
};

// mulberry32: a small, well-known 32-bit PRNG; any fixed seed gives the same sequence everywhere.
function prng(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const cents = (c) => `${Math.floor(c / 100)}.${String(c % 100).padStart(2, '0')}`;
const toCents = (s) => Math.round(Number(s) * 100);
const id = (date, row) => `BANK-${date}-${String(row).padStart(6, '0')}`;

// Good rows: payers in turn, amounts 20.00-166.00, a few ACH and LOCKBOX, paid the day or two before the file.
function goodRows(file, count, rand, paidOn) {
  const methods = ['BANK_BILL_PAY', 'BANK_BILL_PAY', 'BANK_BILL_PAY', 'BANK_BILL_PAY', 'ACH', 'LOCKBOX'];
  return Array.from({ length: count }, (_, k) => ({
    account: PAYERS[k % PAYERS.length],
    cents: 2000 + Math.floor(rand() * 14600),
    paidOn: paidOn[Math.floor(rand() * paidOn.length)],
    method: methods[Math.floor(rand() * methods.length)],
  }));
}

// Spreads the difference to a target total over the rows, a cent at a time, so the total is exact.
function hitTotal(rows, targetCents) {
  let diff = targetCents - rows.reduce((s, r) => s + r.cents, 0);
  const each = Math.trunc(diff / rows.length);
  rows.forEach((r) => (r.cents += each));
  diff -= each * rows.length;
  for (let k = 0; diff !== 0; k++, diff -= Math.sign(diff)) rows[k].cents += Math.sign(diff);
  if (rows.some((r) => r.cents <= 0)) throw new Error('a good row would not be positive');
}

function line(r) {
  return [r.id, r.account, r.amount, r.paidOn, r.method].join(',');
}

function demoFile() {
  const f = DEMO_FILE;
  const fixedGoodCents = Object.values(f.fixed).filter((r) => r.good).reduce((s, r) => s + toCents(r.amount), 0);
  const free = goodRows(f, f.rows - Object.keys(f.fixed).length, prng(1204), ['2026-12-02', '2026-12-03']);
  hitTotal(free, f.postedCents - fixedGoodCents);
  const lines = [HEADER];
  for (let row = 1, k = 0; row <= f.rows; row++) {
    const fx = f.fixed[row];
    const r = fx ? { ...fx, id: fx.id ?? id(f.date, row) } : { ...free[k], amount: cents(free[k++].cents), id: id(f.date, row) };
    lines.push(line(r));
  }
  return lines;
}

// PAY-20261206.csv: clean, 60 rows, fresh ids; never the demo account, so it can drop in any order.
function cleanFile() {
  const rows = goodRows(null, 60, prng(1206), ['2026-12-03', '2026-12-04']);
  return [HEADER, ...rows.map((r, k) => line({ ...r, amount: cents(r.cents), id: id('20261206', k + 1) }))];
}

// PAY-20261207.csv: the second header column is misnamed; the file is rejected whole (BAD_HEADER).
function badHeaderFile() {
  const rows = goodRows(null, 12, prng(1207), ['2026-12-03', '2026-12-04']);
  return [
    HEADER.replace('account_id', 'account_number'),
    ...rows.map((r, k) => line({ ...r, amount: cents(r.cents), id: id('20261207', k + 1) })),
  ];
}

const files = {
  'PAY-20261204.csv': demoFile(),
  'PAY-20261206.csv': cleanFile(),
  'PAY-20261207.csv': badHeaderFile(),
};

const here = dirname(fileURLToPath(import.meta.url));
for (const [name, lines] of Object.entries(files)) {
  writeFileSync(join(here, name), `${lines.join('\n')}\n`);
  console.log(`wrote ${name}: ${lines.length - 1} rows`);
}
