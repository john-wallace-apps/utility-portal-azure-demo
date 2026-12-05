import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { customer, fakeAuth, ready, renderApp } from '../test/renderApp';

describe('the sign-in page', () => {
  it('names the configured identity provider and signs in to "/" by default', async () => {
    const { auth } = renderApp('/sign-in', { status: 'signed-out' });
    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Keycloak' }));
    expect(auth.signIn).toHaveBeenCalledWith('/');
  });

  it('Create an account shows the snackbar', async () => {
    renderApp('/sign-in', { status: 'signed-out' });
    await userEvent.click(screen.getByRole('button', { name: 'Create an account' }));
    expect(await screen.findByText('Not in this demo')).toBeInTheDocument();
  });

  it('says so when the sign-in service cannot be reached', async () => {
    renderApp('/sign-in', { status: 'signed-out' }, fakeAuth({ signIn: async () => { throw new Error('network'); } }));
    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Keycloak' }));
    expect(await screen.findByRole('alert')).toHaveTextContent("couldn't reach the sign-in service");
  });

  it('a signed-in user goes straight home', () => {
    renderApp('/sign-in', ready(customer));
    expect(screen.getByRole('heading', { level: 1, name: /^Good (morning|afternoon|evening), Jordan$/ })).toBeInTheDocument();
  });
});
