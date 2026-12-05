import { ThemeProvider } from '@mui/material';
import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { App } from '../App';
import { AuthProvider, type AuthClient } from '../auth/auth';
import { SessionProvider, type Session, type SessionState } from '../auth/session';
import type { PortalConfig } from '../config';
import { ConfigProvider } from '../configContext';
import { NotInDemoProvider } from '../feedback/NotInDemo';
import { theme } from '../theme';

export const testConfig: PortalConfig = {
  apiBaseUrl: 'http://gateway.test',
  oidc: { authority: 'http://idp.test/realms/demo', clientId: 'portal', scopes: 'openid profile email' },
  identityProviderLabel: 'Keycloak',
};

export const customer: Session = {
  name: 'Jordan Rivera', givenName: 'Jordan', email: 'j.rivera@example.com', accountId: '0000-1234-56', roles: ['customer'],
};
export const opsAdmin: Session = {
  name: 'Avery Patel', givenName: 'Avery', email: 'a.patel@example.com', accountId: null, roles: ['ops-admin'],
};
export const both: Session = { ...customer, roles: ['customer', 'ops-admin'] };
export const noAccount: Session = { ...customer, accountId: null };
export const noRoles: Session = { ...customer, roles: [] };

export const ready = (session: Session): SessionState => ({ status: 'ready', session });

export function fakeAuth(overrides: Partial<AuthClient> = {}): AuthClient {
  return {
    signIn: vi.fn(async () => {}),
    completeSignIn: vi.fn(async () => '/'),
    signOut: vi.fn(async () => {}),
    currentUser: vi.fn(async () => ({ accessToken: 'token-jordan', subject: 'sub-jordan' })),
    renew: vi.fn(async () => false),
    ...overrides,
  };
}

export function renderApp(path: string, session: SessionState, auth: AuthClient = fakeAuth()) {
  const result = render(
    <ThemeProvider theme={theme}>
      <ConfigProvider config={testConfig}>
        <AuthProvider client={auth}>
          <MemoryRouter initialEntries={[path]}>
            <SessionProvider value={session}>
              <NotInDemoProvider>
                <App />
              </NotInDemoProvider>
            </SessionProvider>
          </MemoryRouter>
        </AuthProvider>
      </ConfigProvider>
    </ThemeProvider>,
  );
  return { ...result, auth };
}
