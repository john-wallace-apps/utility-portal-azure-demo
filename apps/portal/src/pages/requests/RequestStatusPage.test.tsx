import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { API_BASE, examples, respondWith } from '../../api/generated/mocks';
import type { ServiceRequest } from '../../requests/timeline';
import { customer, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// The status page against MSW. AC #1 and #2 run on real timers: a handler moves the request on per
// call, and the page's own 3 s poll is what fetches each step.

const sentToBilling = examples.getServiceRequest.sentToBilling.body as unknown as ServiceRequest; // a contract example (read-only `as const`)
const confirmed = examples.getServiceRequest.confirmed.body as unknown as ServiceRequest; // a contract example (read-only `as const`)
const URL = `${API_BASE}/service-requests/:id`;

/** Answers with `bodies` in turn (the last repeats), counting the GETs. */
function serveInTurn(...bodies: ServiceRequest[]) {
  const seen = { count: 0 };
  server.use(http.get(URL, () => HttpResponse.json(bodies[Math.min(seen.count++, bodies.length - 1)])));
  return seen;
}
const progress = () => screen.findByRole('region', { name: 'Progress' });
const heading = () => screen.findByRole('heading', { level: 1, name: 'Move service · SR-10482' });

describe('RequestStatusPage', () => {
  it('shows the in-progress request as the design draws it', async () => {
    renderApp('/requests/SR-10482', ready(customer));
    expect(await heading()).toBeInTheDocument();
    expect(screen.getByText('In progress')).toBeInTheDocument();
    expect(screen.getByText("Submitted December 4 at 9:14 AM. We'll email you when it's confirmed.")).toBeInTheDocument();

    const steps = within(await progress()).getAllByRole('listitem');
    expect(steps.map((s) => s.textContent)).toEqual([
      'SubmittedDec 4, 9:14 AM · from the customer portal',
      'Address and dates checkedDec 4, 9:14 AM',
      'Sent to billing systemDec 4, 9:15 AM',
      'Waiting for confirmationUsually within a few minutes',
      'Confirmed · we\'ll email youNot yet',
    ]);
    expect(steps[3]).toHaveAttribute('aria-current', 'step');

    const details = within(screen.getByRole('region', { name: 'Request details' }));
    expect(details.getByText('42 Elm Street, Columbus · Dec 19')).toBeInTheDocument();
    expect(details.getByText('118 Lakeview Drive, New Albany · Dec 19')).toBeInTheDocument();
    expect(details.getByText(customer.email)).toBeInTheDocument();

    const support = within(screen.getByRole('region', { name: 'For support' }));
    expect(support.getByText('Quote this reference if you call us:')).toBeInTheDocument();
    expect(support.getByText('7f3a9c210b6e4d2a9c5b1e8f3a7d6c40')).toBeInTheDocument();
  });

  it('AC1 + AC2: the timeline advances without a reload, then polling stops at CONFIRMED', async () => {
    const seen = serveInTurn(sentToBilling, confirmed);
    renderApp('/requests/SR-10482', ready(customer));
    expect(await within(await progress()).findByText('Waiting for confirmation')).toBeInTheDocument();

    // The page's next poll (3 s) brings CONFIRMED.
    expect(await screen.findByText('Completed', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(within(await progress()).getByText('Dec 4, 9:16 AM')).toBeInTheDocument();
    expect(screen.queryByText('Waiting for confirmation')).not.toBeInTheDocument();
    const atConfirmed = seen.count;
    expect(atConfirmed).toBe(2);

    // One full interval later, no further GET.
    await new Promise((r) => setTimeout(r, 3500));
    expect(seen.count).toBe(atConfirmed);
  }, 15000);

  it('AC3: a rejected request shows the reason text as received, once', async () => {
    server.use(respondWith('getServiceRequest', 'rejected'));
    renderApp('/requests/SR-10482', ready(customer));
    expect(await screen.findByText('Rejected')).toBeInTheDocument();
    expect(screen.getAllByText("We don't provide gas service at that address.")).toHaveLength(1);
    expect(within(await progress()).getByText('Rejected by billing system')).toBeInTheDocument();
    expect(screen.getByText('Submitted December 4 at 9:14 AM.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Change or cancel' })).not.toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'For support' })).toBeInTheDocument();
  });

  it('a 404 (another account\'s id, or a bad link) shows not found, with the way back and no polling', async () => {
    let calls = 0;
    server.use(http.get(URL, () => { calls++; return HttpResponse.json(examples.getServiceRequest['404'].body, { status: 404 }); }));
    renderApp('/requests/SR-99999', ready(customer));
    expect(await screen.findByText(/We couldn't find that request/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: '← Back to overview' })).toHaveAttribute('href', '/overview');
    await new Promise((r) => setTimeout(r, 3500));
    expect(calls).toBe(1);
  }, 10000);

  it('a failed first load shows Try again, which loads the request', async () => {
    let calls = 0;
    server.use(http.get(URL, () => (++calls === 1 ? HttpResponse.json({ type: 'about:blank', title: 'x', status: 500 }, { status: 500 }) : HttpResponse.json(sentToBilling))));
    const user = userEvent.setup();
    renderApp('/requests/SR-10482', ready(customer));
    expect(await screen.findByText("We couldn't load your request status.")).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await heading()).toBeInTheDocument();
  });

  it('a failed poll keeps the timeline under a notice, and the next poll heals it', async () => {
    let calls = 0;
    server.use(http.get(URL, () => (++calls === 2 ? HttpResponse.json({ type: 'about:blank', title: 'x', status: 503 }, { status: 503 }) : HttpResponse.json(sentToBilling))));
    renderApp('/requests/SR-10482', ready(customer));
    expect(await heading()).toBeInTheDocument();
    expect(await screen.findByText("Couldn't refresh your request status.", {}, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.getByText('Waiting for confirmation')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText("Couldn't refresh your request status.")).not.toBeInTheDocument(), { timeout: 5000 });
  }, 15000);

  it('shows START and STOP details', async () => {
    const start = { ...sentToBilling, type: 'START', details: { type: 'START', start: sentToBilling.details.type === 'MOVE' ? sentToBilling.details.start : null, meterAccess: { phone: '6145550142' }, notifyEmail: false } } as unknown as ServiceRequest;
    serveInTurn(start);
    const first = renderApp('/requests/SR-10482', ready(customer));
    const details = within(await screen.findByRole('region', { name: 'Request details' }));
    expect(details.getByText('Start service')).toBeInTheDocument();
    expect(details.queryByText('Stop service')).not.toBeInTheDocument();
    expect(details.queryByText('Updates to')).not.toBeInTheDocument();
    first.unmount();

    const stop = {
      ...sentToBilling, type: 'STOP',
      details: { type: 'STOP', stop: sentToBilling.details.type === 'MOVE' ? sentToBilling.details.stop : null, finalBill: { delivery: 'MAIL', address: { line1: '9 Oak Court', city: 'Dublin', state: 'OH', postalCode: '43017' } }, finalReading: 'REMOTE' },
    } as unknown as ServiceRequest;
    serveInTurn(stop);
    renderApp('/requests/SR-10482', ready(customer));
    const stopDetails = within(await screen.findByRole('region', { name: 'Request details' }));
    expect(stopDetails.getByText('42 Elm Street, Columbus · Dec 19')).toBeInTheDocument();
    expect(stopDetails.getByText('By mail to 9 Oak Court, Dublin')).toBeInTheDocument();
  });
});
