import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { API_BASE, respondWith } from '../../api/generated/mocks';
import { opsAdmin, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// Payment file runs (NIS-13) against the contract's examples. Unflagged: the happy path, the run states
// the demo shows (RUNNING first, as a file is dropped live), nulls, and known failures. AC #2 (texts) is
// quarantineReasons.test.ts; class 2 is guard.test.tsx.

const RUNS = `${API_BASE}/ops/payment-runs`;
const QUARANTINE = `${API_BASE}/ops/payment-runs/:runId/quarantine`;

const open = async () => {
  renderApp('/ops/payment-files', ready(opsAdmin));
  return screen.findByRole('table', { name: 'Recent files' });
};
const tile = (label: string) => screen.getByRole('region', { name: label });

describe('PaymentRunsPage', () => {
  it('AC #1: tiles from the newest run, in Eastern time, and the dead-letter count', async () => {
    await open();
    expect(within(tile('Last run')).getByText('2:06 AM')).toBeInTheDocument(); // 07:06:43Z; the design's 2:07 rounds
    expect(within(tile('Last run')).getByText('Dec 4 · took 41 s')).toBeInTheDocument();
    expect(within(tile('Rows posted')).getByText('1,842')).toBeInTheDocument();
    expect(within(tile('Rows posted')).getByText('$171,306.18 total')).toBeInTheDocument();
    expect(within(tile('Quarantined')).getByText('3 rows')).toBeInTheDocument();
    expect(within(tile('Quarantined')).getByText('Need review below')).toBeInTheDocument();
    expect(await within(tile('Dead-lettered emails')).findByText('1')).toBeInTheDocument();
    expect(within(tile('Dead-lettered emails')).getByText('Service Bus · last 24 h')).toBeInTheDocument();
  });

  it('AC #1: the runs table, with the rejected file and its dashes', async () => {
    const table = await open();
    const rows = within(table).getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell').map((c) => c.textContent));
    expect(rows).toEqual([
      ['PAY-20261204.csv', 'Dec 4, 2:06 AM', '1,845', '1,842', '3', 'Needs review'],
      ['PAY-20261203.csv', 'Dec 3, 2:05 AM', '1,611', '1,611', '0', 'Posted'],
      ['PAY-20261202.csv', 'Dec 2, 2:06 AM', '1,977', '1,977', '0', 'Posted'],
      ['PAY-20261201.csv', 'Dec 1, 2:09 AM', '—', '0', '—', 'Rejected · bad header'],
    ]);
  });

  it("AC #1, #2: the newest run's quarantined rows, with the contract's texts and the ops detail", async () => {
    await open();
    expect(screen.getByRole('heading', { name: 'Quarantined rows · PAY-20261204.csv' })).toBeInTheDocument();
    const table = await screen.findByRole('table', { name: 'Quarantined rows' });
    const rows = within(table).getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell').map((c) => c.textContent));
    expect(rows).toEqual([
      ['212', '0000-9981-02', '54.10', 'Account not found in billing system'],
      ['877', '0000-4410-77', '120.00', 'Duplicate payment ID (already posted)Already posted 2026-12-03 in 00000000-0000-4000-8000-000000001203'],
      ['1,503', '0000-2307-15', '12O.50', "Amount is missing or isn't a valid positive amount"],
    ]);
  });

  it.each(['Download', 'Reprocess selected'])('%s says "Not in this demo"', async (name) => {
    await open();
    await userEvent.click(screen.getByRole('button', { name }));
    expect(await screen.findByText(/not in this demo/i)).toBeInTheDocument();
  });

  it('a rejected newest file: dashes for the last run and rows posted, and why (NIS-49 F2)', async () => {
    const examples = (await import('../../api/generated/mocks')).examples;
    const runs = examples.getPaymentRuns.default.body as unknown as { status: string }[];
    const rejected = runs.find((r) => r.status === 'REJECTED')!;
    server.use(http.get(RUNS, () => HttpResponse.json([rejected, ...runs.filter((r) => r !== rejected)])));
    await open();
    expect(within(tile('Last run')).getByText('—')).toBeInTheDocument();
    expect(within(tile('Last run')).getByText('Rejected · bad header')).toBeInTheDocument();
    expect(within(tile('Rows posted')).getByText('—')).toBeInTheDocument();
    expect(within(tile('Rows posted')).queryByText(/total/)).not.toBeInTheDocument();
    expect(within(tile('Quarantined')).getByText('—')).toBeInTheDocument();
  });

  it('when the rows below belong to an older file, the Quarantined tile says so (NIS-49 F1)', async () => {
    const examples = (await import('../../api/generated/mocks')).examples;
    const runs = examples.getPaymentRuns.default.body as unknown as { status: string; rowsQuarantined: number | null }[];
    const clean = runs.find((r) => r.status === 'POSTED')!;
    server.use(http.get(RUNS, () => HttpResponse.json([{ ...clean, fileName: 'PAY-20261205.csv', runId: '00000000-0000-4000-8000-000000001205' }, ...runs])));
    await open();
    expect(within(tile('Quarantined')).getByText('0 rows')).toBeInTheDocument();
    expect(within(tile('Quarantined')).getByText('Older file below')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Quarantined rows · PAY-20261204.csv' })).toBeInTheDocument();
  });

  it('a file still running: "Running", no duration, dashes, and a Processing chip', async () => {
    server.use(respondWith('getPaymentRuns', 'running'));
    const table = await open();
    expect(within(tile('Last run')).getByText('Running')).toBeInTheDocument();
    expect(within(tile('Last run')).getByText('Started Dec 5, 2:04 AM')).toBeInTheDocument();
    expect(within(tile('Rows posted')).getByText('—')).toBeInTheDocument();
    expect(within(tile('Quarantined')).getByText('—')).toBeInTheDocument();
    expect(within(table).getByText('Processing')).toBeInTheDocument();
    expect(screen.getByText('No rows need review.')).toBeInTheDocument();
  });

  it('file fields are shown as plain text, never markup; a missing field is a dash', async () => {
    server.use(http.get(QUARANTINE, () => HttpResponse.json([
      { rowNumber: 9, accountId: null, amountRaw: '<b>1</b>', reasonCode: 'SOMETHING_NEW', detail: null },
    ])));
    await open();
    const table = await screen.findByRole('table', { name: 'Quarantined rows' });
    expect(within(table).getByText('<b>1</b>')).toBeInTheDocument();
    expect(table.querySelector('b')).toBeNull();
    expect(within(table).getByText('—')).toBeInTheDocument();
    expect(within(table).getByText('SOMETHING_NEW')).toBeInTheDocument(); // unknown code: itself, never blank
  });

  it('no files yet', async () => {
    server.use(http.get(RUNS, () => HttpResponse.json([])));
    renderApp('/ops/payment-files', ready(opsAdmin));
    expect(await screen.findByText('No payment files yet.')).toBeInTheDocument();
  });

  it('a failed load shows fixed copy, not the server text', async () => {
    server.use(http.get(RUNS, () => HttpResponse.json({ detail: 'SECRET' }, { status: 500 })));
    renderApp('/ops/payment-files', ready(opsAdmin));
    expect(await screen.findByText("We couldn't load your payment file runs.")).toBeInTheDocument();
    expect(screen.queryByText(/SECRET/)).not.toBeInTheDocument();
  });
});
