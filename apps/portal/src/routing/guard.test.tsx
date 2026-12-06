import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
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

// What only an ops screen shows: the ops app bar, the NIS-13 placeholder, the work queue (NIS-12).
function expectNoOpsScreen() {
  expect(screen.queryByText(/Operations/)).not.toBeInTheDocument();
  expect(screen.queryByText(/arrives with NIS-13/)).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: WORK_QUEUE_HEADING })).not.toBeInTheDocument();
}

// Every request the app sends, so a test can prove no ops data (work items carry service addresses)
// was fetched for someone without the role. Every /ops mock answers 200, so only a recorder sees it.
const requested: string[] = [];
const record = ({ request }: { request: Request }) => { requested.push(new URL(request.url).pathname); };
beforeEach(() => { requested.length = 0; server.events.on('request:start', record); });
afterEach(() => { server.events.removeListener('request:start', record); });
const settle = () => new Promise((resolve) => setTimeout(resolve, 50));
const opsRequests = () => requested.filter((p) => /\/ops\//.test(p));

describe('ops routes', () => {
  it('the table has ops routes to test', () => {
    expect(opsRoutes.length).toBeGreaterThan(0);
  });

  it.each(opsRoutes)('a customer opening %s by URL gets not-authorised, no ops screen and no ops request', async (path) => {
    renderApp(path, ready(customer));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle();
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('a signed-in user with no roles opening %s gets not-authorised and no ops request', async (path) => {
    renderApp(path, ready(noRoles));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle();
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('while the session loads, %s shows a spinner, no ops screen and no ops request', async (path) => {
    renderApp(path, { status: 'loading' });
    expect(screen.getByRole('progressbar', { name: 'Loading' })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle();
    expect(opsRequests()).toEqual([]);
  });

  it.each(opsRoutes)('when the session fails to load, %s shows the error page, no ops screen and no ops request', async (path) => {
    renderApp(path, { status: 'error' });
    expect(screen.getByRole('heading', { name: "We couldn't load your account" })).toBeInTheDocument();
    expectNoOpsScreen();
    await settle();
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
    renderApp(path, ready(opsAdmin));
    expect(screen.getByText('Demo Utility Co. · Operations')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: "You don't have access to this page" })).not.toBeInTheDocument();
    await settle(); // let this screen's requests start here, not in the next test's recorder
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

// Pinned to the literal path, NOT taken from the route table (NIS-12 counsel, risk): if the work queue
// moved out of the ops section, the table-driven tests above would follow it and stay green.
describe('the work queue at /ops/work-queue (class 2, independent of the route table)', () => {
  it.each([['a customer', customer], ['a user with no roles', noRoles]])(
    '%s gets not-authorised, no work queue and no ops request',
    async (_, session) => {
      renderApp('/ops/work-queue', ready(session));
      expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
      expect(screen.queryByRole('heading', { name: WORK_QUEUE_HEADING })).not.toBeInTheDocument();
      await settle();
      expect(opsRequests()).toEqual([]);
    },
  );

  it('an ops-admin gets the work queue, and the recorder sees its request (the control)', async () => {
    renderApp('/ops/work-queue', ready(opsAdmin));
    expect(await screen.findByRole('heading', { name: WORK_QUEUE_HEADING })).toBeInTheDocument();
    await screen.findByText('SR-10482');
    expect(opsRequests()).toContain('/api/ops/work-queue');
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
    expect(screen.getByRole('heading', { name: 'Payment file runs' })).toBeInTheDocument();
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
