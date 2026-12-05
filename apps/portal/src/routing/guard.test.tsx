import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { both, customer, fakeAuth, noAccount, noRoles, opsAdmin, ready, renderApp } from '../test/renderApp';
import { sections } from './routes';

// Class 2 in the UI (flagged): a non-ops-admin never reaches an ops screen, by nav or by URL. The
// routes come from the route table, so a route added to the ops section is covered automatically.

const urlFor = (path: string) => path.replace(':id', 'SR-10482');
const routesOf = (name: string) => sections.find((s) => s.name === name)!.routes.map((r) => urlFor(r.path));
const opsRoutes = routesOf('ops');
const customerRoutes = routesOf('customer');

// What only an ops screen shows: the ops app bar and the ops placeholders' card names.
function expectNoOpsScreen() {
  expect(screen.queryByText(/Operations/)).not.toBeInTheDocument();
  expect(screen.queryByText(/arrives with NIS-1[23]/)).not.toBeInTheDocument();
}

describe('ops routes', () => {
  it('the table has ops routes to test', () => {
    expect(opsRoutes.length).toBeGreaterThan(0);
  });

  it.each(opsRoutes)('a customer opening %s by URL gets not-authorised, and no ops screen', (path) => {
    renderApp(path, ready(customer));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
  });

  it.each(opsRoutes)('a signed-in user with no roles opening %s gets not-authorised', (path) => {
    renderApp(path, ready(noRoles));
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expectNoOpsScreen();
  });

  it.each(opsRoutes)('while the session loads, %s shows a spinner and no ops screen', (path) => {
    renderApp(path, { status: 'loading' });
    expect(screen.getByRole('progressbar', { name: 'Loading' })).toBeInTheDocument();
    expectNoOpsScreen();
  });

  it.each(opsRoutes)('when the session fails to load, %s shows the error page and no ops screen', (path) => {
    renderApp(path, { status: 'error' });
    expect(screen.getByRole('heading', { name: "We couldn't load your account" })).toBeInTheDocument();
    expectNoOpsScreen();
  });

  it.each(opsRoutes)('signed out, %s goes to sign-in and returns there afterwards', async (path) => {
    const { auth } = renderApp(path, { status: 'signed-out' });
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expectNoOpsScreen();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Keycloak' }));
    expect(auth.signIn).toHaveBeenCalledWith(path);
  });

  it.each(opsRoutes)('an ops-admin opening %s sees the ops screen', (path) => {
    renderApp(path, ready(opsAdmin));
    expect(screen.getByText('Demo Utility Co. · Operations')).toBeInTheDocument();
    expect(screen.getByText(/arrives with NIS-1[23]/)).toBeInTheDocument();
  });

  it('a customer is never shown ops nav items', () => {
    renderApp('/overview', ready(customer));
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).queryByText(/payment files/i)).not.toBeInTheDocument();
    expect(within(nav).queryByText(/dead-letter/i)).not.toBeInTheDocument();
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
