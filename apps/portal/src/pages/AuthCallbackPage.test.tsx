import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { customer, fakeAuth, ready, renderApp } from '../test/renderApp';

describe('/auth/callback', () => {
  it('finishes sign-in and goes to the checked return path', async () => {
    const auth = fakeAuth({ completeSignIn: async () => '/billing' });
    renderApp('/auth/callback?code=abc&state=xyz', ready(customer), auth);
    expect(await screen.findByRole('heading', { name: 'Billing' })).toBeInTheDocument();
  });

  it('on failure offers a way back to sign-in', async () => {
    const auth = fakeAuth({ completeSignIn: async () => { throw new Error('state mismatch'); } });
    renderApp('/auth/callback?error=access_denied', { status: 'signed-out' }, auth);
    expect(await screen.findByRole('heading', { name: "Sign-in didn't complete" })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Try again' })).toHaveAttribute('href', '/sign-in');
  });
});
