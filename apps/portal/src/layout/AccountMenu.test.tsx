import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { both, customer, ready, renderApp } from '../test/renderApp';

describe('the avatar menu', () => {
  it('shows initials, then name and email', async () => {
    renderApp('/overview', ready(customer));
    const button = screen.getByRole('button', { name: 'Account menu' });
    expect(button).toHaveTextContent('JR');
    await userEvent.click(button);
    expect(screen.getByText('Jordan Rivera')).toBeInTheDocument();
    expect(screen.getByText('j.rivera@example.com')).toBeInTheDocument();
  });

  it('Profile & settings shows the Not in this demo snackbar', async () => {
    renderApp('/overview', ready(customer));
    await userEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    await userEvent.click(screen.getByRole('menuitem', { name: 'Profile & settings' }));
    expect(await screen.findByText('Not in this demo')).toBeInTheDocument();
  });

  it('Sign out signs out', async () => {
    const { auth } = renderApp('/overview', ready(customer));
    await userEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    await userEvent.click(screen.getByRole('menuitem', { name: 'Sign out' }));
    expect(auth.signOut).toHaveBeenCalledTimes(1);
  });

  it('offers the ops console only to a user who also has ops-admin', async () => {
    renderApp('/overview', ready(both));
    await userEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    await userEvent.click(screen.getByRole('menuitem', { name: 'Operations console' }));
    expect(screen.getByText('Demo Utility Co. · Operations')).toBeInTheDocument();
  });

  it('does not offer the ops console to a customer', async () => {
    renderApp('/overview', ready(customer));
    await userEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    expect(screen.queryByRole('menuitem', { name: 'Operations console' })).not.toBeInTheDocument();
  });
});
