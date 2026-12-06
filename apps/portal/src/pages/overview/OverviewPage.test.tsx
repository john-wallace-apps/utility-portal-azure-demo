import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { AccountSummary, ActivityItem } from '../../account/queries';
import { API_BASE, examples } from '../../api/generated/mocks';
import { customer, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// The Overview against MSW: the contract's default examples, with hand-written handlers (typed by
// the generated schema) for the cases the contract has no example for.

const summary = examples.getAccountSummary.default.body as AccountSummary;
const serveSummary = (patch: Partial<AccountSummary>) =>
  server.use(http.get(`${API_BASE}/account/summary`, () => HttpResponse.json({ ...summary, ...patch })));
const serveActivity = (items: ActivityItem[]) => server.use(http.get(`${API_BASE}/account/activity`, () => HttpResponse.json(items)));
const failing = (status = 500) => () =>
  HttpResponse.json({ type: 'about:blank', title: 'Internal error', status, detail: 'secret stack trace' }, { status });

const card = (name: string) => screen.findByRole('region', { name });

describe('OverviewPage', () => {
  it('shows the summary cards from the default example', async () => {
    renderApp('/overview', ready(customer));
    expect(screen.getByRole('heading', { level: 1, name: /^Good (morning|afternoon|evening), Jordan$/ })).toBeInTheDocument();
    expect(await screen.findByText('Account 0000-1234-56 · 42 Elm Street, Columbus, OH')).toBeInTheDocument();

    const due = within(await card('Amount due'));
    expect(due.getByText('$128.47')).toBeInTheDocument();
    expect(due.getByText('Due December 18')).toBeInTheDocument();

    const last = within(await card('Last payment'));
    expect(last.getByText('$96.20')).toBeInTheDocument();
    expect(last.getByText('Posted December 2 from the nightly bank file')).toBeInTheDocument();
    expect(last.getByRole('link', { name: 'PAYMENT HISTORY' })).toHaveAttribute('href', '/billing');

    const service = within(await card('Service'));
    expect(service.getByText('Active · Gas')).toBeInTheDocument();
    expect(service.getByText('1 open request: move service')).toBeInTheDocument();
    expect(service.getByRole('link', { name: 'VIEW STATUS' })).toHaveAttribute('href', '/requests/SR-10482');
  });

  it('renders the activity feed newest first, with DETAILS only on the open request', async () => {
    renderApp('/overview', ready(customer));
    const feed = await card('Account activity');
    const rows = await within(feed).findAllByRole('listitem');
    expect(rows.map((r) => r.textContent)).toEqual([
      'Move service · SR-10482Sent to billing system · Dec 4, 9:15 AMIn progressDETAILS',
      'Payment posted · $96.20Bank file PAY-20261202 · Dec 2Posted',
      'Bill issued · $128.47November statement · Nov 28Issued',
      'Start service · SR-10311Confirmed by billing system · Nov 15Completed',
    ]);
    const details = within(feed).getAllByRole('link', { name: 'DETAILS' });
    expect(details).toHaveLength(1);
    expect(details[0]).toHaveAttribute('href', '/requests/SR-10482');
  });

  it('asks for the contract default page size', async () => {
    let url: URL | null = null;
    server.use(http.get(`${API_BASE}/account/activity`, ({ request }) => {
      url = new URL(request.url);
      return HttpResponse.json([]);
    }));
    renderApp('/overview', ready(customer));
    await waitFor(() => expect(url?.searchParams.get('limit')).toBe('20'));
  });

  it('shows a rejected request with its chip', async () => {
    serveActivity([{ kind: 'REQUEST', requestId: 'SR-2', requestType: 'STOP', status: 'REJECTED', occurredAt: '2026-12-04T14:16:40Z' }]);
    renderApp('/overview', ready(customer));
    const row = await within(await card('Account activity')).findByRole('listitem');
    expect(row).toHaveTextContent('Stop service · SR-2Rejected by billing system · Dec 4Rejected');
  });

  it('handles a new account: no payment, no open request, no activity', async () => {
    serveSummary({ lastPayment: null, openRequestCount: 0, newestOpenRequest: null, dueDate: null });
    serveActivity([]);
    renderApp('/overview', ready(customer));
    const last = within(await card('Last payment'));
    expect(last.getByText('No payments yet')).toBeInTheDocument();
    const service = within(await card('Service'));
    expect(service.getByText('No open requests')).toBeInTheDocument();
    expect(service.queryByRole('link', { name: 'VIEW STATUS' })).not.toBeInTheDocument();
    expect(within(await card('Amount due')).queryByText(/^Due /)).not.toBeInTheDocument();
    expect(await screen.findByText('No activity yet.')).toBeInTheDocument();
  });

  it('says nothing is due once the balance is paid, and shows a credit', async () => {
    serveSummary({ amountDue: '0.00' });
    const { unmount } = renderApp('/overview', ready(customer));
    let due = within(await card('Amount due'));
    expect(due.getByText('$0.00')).toBeInTheDocument();
    expect(due.getByText('Nothing due')).toBeInTheDocument();
    expect(due.queryByText(/December 18/)).not.toBeInTheDocument();
    unmount();

    serveSummary({ amountDue: '-12.40' });
    renderApp('/overview', ready(customer));
    due = within(await card('Amount due'));
    expect(due.getByText('$12.40 credit')).toBeInTheDocument();
    expect(due.getByText('Nothing due')).toBeInTheDocument();
  });

  it('a failed activity read shows fixed copy and Try again, which refetches; the cards still render', async () => {
    let calls = 0;
    server.use(http.get(`${API_BASE}/account/activity`, () => (++calls === 1 ? failing()() : HttpResponse.json(examples.getAccountActivity.default.body))));
    const user = userEvent.setup();
    renderApp('/overview', ready(customer));
    expect(await screen.findByText("We couldn't load your account activity.")).toBeInTheDocument();
    expect(screen.queryByText(/secret stack trace/)).not.toBeInTheDocument();
    expect(within(await card('Amount due')).getByText('$128.47')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await within(await card('Account activity')).findAllByRole('listitem')).toHaveLength(4);
    expect(calls).toBe(2);
  });

  it('a failed refresh keeps the shown activity under a notice; Try again clears it (NIS-44)', async () => {
    const user = userEvent.setup();
    const { queryClient } = renderApp('/overview', ready(customer));
    const activity = await card('Account activity');
    expect(await within(activity).findAllByRole('listitem')).toHaveLength(4);

    server.use(http.get(`${API_BASE}/account/activity`, failing()));
    await act(() => queryClient.refetchQueries({ queryKey: ['account', 'activity'] }));
    expect(await within(activity).findByText("Couldn't refresh your account activity.")).toBeInTheDocument();
    expect(within(activity).getAllByRole('listitem')).toHaveLength(4);
    expect(screen.queryByText("We couldn't load your account activity.")).not.toBeInTheDocument();

    server.resetHandlers();
    await user.click(within(activity).getByRole('button', { name: 'Try again' }));
    await waitFor(() => expect(within(activity).queryByText("Couldn't refresh your account activity.")).not.toBeInTheDocument());
    expect(within(activity).getAllByRole('listitem')).toHaveLength(4);
  });

  it('a failed summary read leaves the feed and Manage service working', async () => {
    server.use(http.get(`${API_BASE}/account/summary`, failing(503)));
    renderApp('/overview', ready(customer));
    expect(await screen.findByText("We couldn't load your account summary.")).toBeInTheDocument();
    expect(screen.getByText('Account 0000-1234-56')).toBeInTheDocument();
    expect(await within(await card('Account activity')).findAllByRole('listitem')).toHaveLength(4);
    expect(screen.getByRole('link', { name: /Move service/ })).toHaveAttribute('href', '/requests/new');
  });

  it('shows a loading state per panel', async () => {
    renderApp('/overview', ready(customer));
    expect(screen.getByRole('status', { name: 'Loading your account summary' })).toBeInTheDocument();
    expect(screen.getByRole('status', { name: 'Loading your account activity' })).toBeInTheDocument();
    await card('Amount due');
  });

  it('PAY NOW shows the Not in this demo snackbar', async () => {
    const user = userEvent.setup();
    renderApp('/overview', ready(customer));
    await user.click(await screen.findByRole('button', { name: 'Pay now' }));
    expect(await screen.findByText('Not in this demo')).toBeInTheDocument();
  });
});
