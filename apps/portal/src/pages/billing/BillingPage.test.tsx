import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { AccountSummary, Payment } from '../../account/queries';
import { API_BASE, examples } from '../../api/generated/mocks';
import { customer, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// Billing against MSW: the contract's default examples, plus hand-written handlers (typed by the
// generated schema) for the paid-up, empty and failure cases.

const summary = examples.getAccountSummary.default.body as AccountSummary;
const region = (name: string) => screen.findByRole('region', { name });
const failing = () => HttpResponse.json({ type: 'about:blank', title: 'Internal error', status: 500 }, { status: 500 });

describe('BillingPage', () => {
  it('shows the current bill and last payment from the summary, labelled by the newest statement', async () => {
    renderApp('/billing', ready(customer));
    expect(screen.getByRole('heading', { level: 1, name: 'Billing' })).toBeInTheDocument();
    expect(screen.getByText('Account 0000-1234-56')).toBeInTheDocument();

    const bill = within(await region('Current bill'));
    expect(bill.getByText('$128.47')).toBeInTheDocument();
    expect(await bill.findByText('November statement · due December 18')).toBeInTheDocument();

    const last = within(await region('Last payment'));
    expect(last.getByText('$96.20')).toBeInTheDocument();
    expect(last.getByText('Posted December 2 · bank bill pay')).toBeInTheDocument();

    expect(within(await region('Autopay')).getByText('Off')).toBeInTheDocument();
  });

  it('after the nightly file pays the balance, Billing shows the summary balance, not the statement amount', async () => {
    // The demo's last beat (PAY-20261204 row 117): balance 0.00, the newest statement still 128.47.
    server.use(http.get(`${API_BASE}/account/summary`, () => HttpResponse.json({ ...summary, amountDue: '0.00' })));
    renderApp('/billing', ready(customer));
    const bill = within(await region('Current bill'));
    expect(bill.getByText('$0.00')).toBeInTheDocument();
    expect(bill.getByText('Nothing due')).toBeInTheDocument();
    expect(bill.queryByText('$128.47')).not.toBeInTheDocument();
  });

  it('renders the statements table', async () => {
    renderApp('/billing', ready(customer));
    const table = await screen.findByRole('table', { name: 'Statements' });
    const rows = within(table).getAllByRole('row').slice(1);
    expect(rows.map((r) => within(r).getAllByRole('cell').slice(0, 4).map((c) => c.textContent))).toEqual([
      ['November 2026', 'Oct 29 – Nov 26', '$128.47', 'Dec 18'],
      ['October 2026', 'Sep 29 – Oct 28', '$96.20', 'Nov 18'],
      ['September 2026', 'Aug 29 – Sep 28', '$64.85', 'Oct 18'],
      ['August 2026', 'Jul 30 – Aug 28', '$58.12', 'Sep 18'],
    ]);
  });

  it('renders the payment history with the bank file each payment arrived in', async () => {
    renderApp('/billing', ready(customer));
    const table = await screen.findByRole('table', { name: 'Payments' });
    const rows = within(table).getAllByRole('row').slice(1);
    expect(rows.map((r) => within(r).getAllByRole('cell').map((c) => c.textContent))).toEqual([
      ['Dec 2, 2026', '$96.20', 'Bank bill pay', 'PAY-20261202', 'Posted'],
      ['Nov 3, 2026', '$64.85', 'Bank bill pay', 'PAY-20261103', 'Posted'],
      ['Oct 2, 2026', '$58.12', 'Bank bill pay', 'PAY-20261002', 'Posted'],
    ]);
  });

  it('labels each payment method', async () => {
    const payments: Payment[] = [
      { id: 'A', postedOn: '2026-12-03', amount: '10.00', method: 'ACH', fileName: 'PAY-20261203.csv', status: 'POSTED' },
      { id: 'L', postedOn: '2026-12-02', amount: '20.00', method: 'LOCKBOX', fileName: 'PAY-20261202.csv', status: 'POSTED' },
    ];
    server.use(http.get(`${API_BASE}/account/payments`, () => HttpResponse.json(payments)));
    renderApp('/billing', ready(customer));
    const table = await screen.findByRole('table', { name: 'Payments' });
    expect(within(table).getByText('ACH')).toBeInTheDocument();
    expect(within(table).getByText('Lockbox')).toBeInTheDocument();
  });

  it('shows empty statements and payments', async () => {
    server.use(
      http.get(`${API_BASE}/account/statements`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/account/payments`, () => HttpResponse.json([])),
    );
    renderApp('/billing', ready(customer));
    expect(await screen.findByText('No statements yet.')).toBeInTheDocument();
    expect(await screen.findByText('No payments yet.')).toBeInTheDocument();
    // Without a statement, the current bill keeps its due date.
    expect(within(await region('Current bill')).getByText('Due December 18')).toBeInTheDocument();
  });

  it('a failed payments read leaves the statements and cards rendered', async () => {
    server.use(http.get(`${API_BASE}/account/payments`, failing));
    renderApp('/billing', ready(customer));
    expect(await screen.findByText("We couldn't load your payments.")).toBeInTheDocument();
    expect(await screen.findByRole('table', { name: 'Statements' })).toBeInTheDocument();
    expect(within(await region('Current bill')).getByText('$128.47')).toBeInTheDocument();
  });

  it('Pay now, View bill, View PDF and Set up autopay each show the Not in this demo snackbar', async () => {
    const user = userEvent.setup();
    renderApp('/billing', ready(customer));
    const controls = [
      await screen.findByRole('button', { name: 'Pay now' }),
      screen.getByRole('button', { name: 'View bill' }),
      (await screen.findAllByRole('button', { name: /^View PDF/ }))[0],
      screen.getByRole('button', { name: 'Set up autopay' }),
    ];
    for (const control of controls) {
      await user.click(control);
      expect(await screen.findByText('Not in this demo')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'OK' }));
      await screen.findByRole('button', { name: 'Pay now' });
    }
  });
});
