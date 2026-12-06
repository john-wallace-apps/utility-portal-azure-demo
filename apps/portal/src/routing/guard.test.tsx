import type { QueryClient } from '@tanstack/react-query';
import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { PAYMENT_RUNS_HEADING } from '../pages/ops/PaymentRunsPage';
import { WORK_QUEUE_HEADING } from '../pages/ops/WorkQueuePage';
import { both, customer, fakeAuth, noAccount, noRoles, opsAdmin, ready, renderApp } from '../test/renderApp';
import { server } from '../test/server';
import { sections } from './routes';

// Class 2 in the UI (flagged): a non-ops-admin never reaches an ops screen, by nav or by URL. The
// routes come from the route table, so a route added to the ops section is covered automatically.

const urlFor = (path: string) => path.replace(':id', 'SR-10482');
const routesOf = (name: string) => sections.find((s) => s.name === name)!.routes.map((r) => urlFor(r.path));
const opsRoutes = routesOf('ops');
const customerRoutes = routesOf('customer');

// Every ops screen, by its LITERAL path: its heading, the request it sends first, and a value from that
// request's default example. Written out, not taken from the route table, so the pinned tests below
// cannot follow a route that moves out of the ops section (NIS-12 counsel, risk).
const OPS_SCREENS = [
  { path: '/ops/payment-files', heading: PAYMENT_RUNS_HEADING, request: '/api/ops/payment-runs', shows: 'PAY-20261204.csv' },
  { path: '/ops/work-queue', heading: WORK_QUEUE_HEADING, request: '/api/ops/work-queue', shows: 'SR-10482' },
];

// What only an ops screen shows: the ops app bar and each ops screen's heading.
function expectNoOpsScreen() {
  expect(screen.queryByText(/Operations/)).not.toBeInTheDocument();
  for (const { heading } of OPS_SCREENS) expect(screen.queryByRole('heading', { name: heading })).not.toBeInTheDocument();
}

// Every request the app sends, so a test can prove no ops data (work items carry service addresses)
// was fetched for someone without the role. Every /ops mock answers 200, so only a recorder sees it.
const requested: string[] = [];
const record = ({ request }: { request: Request }) => { requested.push(new URL(request.url).pathname); };
beforeEach(() => { requested.length = 0; server.events.on('request:start', record); });
afterEach(() => { server.events.removeListener('request:start', record); });
// A positive settle, not a fixed delay (NIS-49 O3): flush React's effects (where a screen's queries
// start), then wait until no query is fetching. A request a wrongly shown ops screen sent has then
// reached the recorder, however slow the machine; the control below proves it does.
async function settle(queryClient: QueryClient) {
  await act(async () => {});
  await waitFor(() => expect(queryClient.isFetching()).toBe(0));
}
const opsRequests = () => requested.filter((p) => /\/ops\//.test(p));

describe('ops routes', () => {
  it('the table has ops routes to test', () => {
    expect(opsRoutes.length).toBeGreaterThan(0);
  });

  it.each(opsRoutes)('a customer opening %s by URL gets not-authorised, no ops screen and no ops request', async (path) => {
    const { queryClient } = renderApp(path, ready(customer));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle(queryClient);
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('a signed-in user with no roles opening %s gets not-authorised and no ops request', async (path) => {
    const { queryClient } = renderApp(path, ready(noRoles));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle(queryClient);
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('while the session loads, %s shows a spinner, no ops screen and no ops request', async (path) => {
    const { queryClient } = renderApp(path, { status: 'loading' });
    expect(screen.getByRole('progressbar', { name: 'Loading' })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle(queryClient);
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('when the session fails to load, %s shows the error page, no ops screen and no ops request', async (path) => {
    const { queryClient } = renderApp(path, { status: 'error' });
    expect(screen.getByRole('heading', { name: "We couldn't load your account" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle(queryClient);
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('signed out, %s goes to sign-in and returns there afterwards', async (path) => {
    const { auth } = renderApp(path, { status: 'signed-out' });
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expectNoOpsScreen();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Keycloak' }));
    expect(auth.signIn).toHaveBeenCalledWith(path);
  });

  it.each(opsRoutes)('an ops-admin opening %s sees the ops screen', async (path) => {
    const { queryClient } = renderApp(path, ready(opsAdmin));
    expect(screen.getByText('Demo Utility Co. · Operations')).toBeInTheDocument();
    const screenOf = OPS_SCREENS.find((o) => o.path === path);
    expect(screenOf, `add ${path} to OPS_SCREENS`).toBeDefined();
    expect(screen.getByRole('heading', { level: 1, name: screenOf!.heading })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: "You don't have access to this page" })).not.toBeInTheDocument();
    await settle(queryClient); // let this screen's requests start here, not in the next test's recorder
  });

  it('a customer is never shown ops nav items', () => {
    renderApp('/overview', ready(customer));
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).queryByText(/payment files/i)).not.toBeInTheDocument();
    expect(within(nav).queryByText(/dead-letter/i)).not.toBeInTheDocument();
    // The customer nav has its own "Service requests" (/requests/new), so check where links go.
    const hrefs = within(nav).queryAllByRole('link').map((a) => a.getAttribute('href') ?? '');
    expect(hrefs.length).toBeGreaterThan(0);
    expect(hrefs.filter((h) => h.startsWith('/ops'))).toEqual([]);
  });
});

// Pinned to the literal paths in OPS_SCREENS, NOT taken from the route table (NIS-12 counsel, risk): if
// an ops screen moved out of the ops section, the table-driven tests above would follow it and stay green.
describe.each(OPS_SCREENS)('$path (class 2, independent of the route table)', ({ path, heading, request, shows }) => {
  it.each([['a customer', customer], ['a user with no roles', noRoles]])(
    '%s gets not-authorised, no ops screen and no ops request',
    async (_, session) => {
      const { queryClient } = renderApp(path, ready(session));
      expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
      expect(screen.queryByRole('heading', { name: heading })).not.toBeInTheDocument();
      await settle(queryClient);
      expect(opsRequests()).toEqual([]);
    },
  );

  it('settle() waits for an ops screen\'s request, so "no ops request" cannot pass early (the settle control)', async () => {
    const { queryClient } = renderApp(path, ready(opsAdmin));
    await settle(queryClient);
    expect(opsRequests()).toContain(request);
  });

  it('an ops-admin gets the screen, and the recorder sees its request (the control)', async () => {
    renderApp(path, ready(opsAdmin));
    expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument();
    await screen.findByText(shows);
    expect(opsRequests()).toContain(request);
  });
});

describe('customer routes (D2: customer role AND an account)', () => {
  it.each(customerRoutes)('a customer opening %s sees it', (path) => {
    renderApp(path, ready(customer));
    expect(screen.getByRole('navigation', { name: 'Main' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: "You don't have access to this page" })).not.toBeInTheDocument();
  });

  it.each(customerRoutes)('a customer-role user with no account opening %s gets not-authorised', (path) => {
    renderApp(path, ready(noAccount));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
  });

  it.each(customerRoutes)('an ops-only user opening %s gets not-authorised, with a way to the ops console', async (path) => {
    renderApp(path, ready(opsAdmin));
    await userEvent.click(screen.getByRole('link', { name: 'Back to your home page' }));
    expect(screen.getByText('Demo Utility Co. · Operations')).toBeInTheDocument();
  });
});

describe('home ("/")', () => {
  it('sends a customer to the overview', () => {
    renderApp('/', ready(customer));
    expect(screen.getByRole('heading', { level: 1, name: /^Good (morning|afternoon|evening), Jordan$/ })).toBeInTheDocument();
  });

  it('sends an ops-only user to the ops console', () => {
    renderApp('/', ready(opsAdmin));
    expect(screen.getByRole('heading', { name: PAYMENT_RUNS_HEADING })).toBeInTheDocument();
  });

  it('sends a user with both roles to their account', () => {
    renderApp('/', ready(both));
    expect(screen.getByRole('heading', { level: 1, name: /^Good (morning|afternoon|evening), Jordan$/ })).toBeInTheDocument();
  });

  it.each([['no account', noAccount], ['no roles', noRoles]])(
    'sends a user with %s to the no-account page, which offers Sign out',
    async (_, session) => {
      const { auth } = renderApp('/', ready(session));
      expect(screen.getByRole('heading', { name: 'No account is linked to this sign-in' })).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));
      expect(auth.signOut).toHaveBeenCalled();
    },
  );

  it('signed out, goes to sign-in', () => {
    renderApp('/', { status: 'signed-out' }, fakeAuth());
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('an unknown path shows not found', () => {
    renderApp('/nope', ready(customer));
    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });
});
