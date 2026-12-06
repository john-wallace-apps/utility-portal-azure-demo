import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { StrictMode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { ApiProvider } from '../api/ApiProvider';
import { createApiClient } from '../api/client';
import { AuthProvider, type CurrentUser } from '../auth/auth';
import { SessionProvider } from '../auth/session';
import { useSession } from '../auth/useSession';
import { ConfigProvider } from '../configContext';
import { NotInDemoProvider } from '../feedback/NotInDemo';
import { fakeAuth, testConfig } from '../test/renderApp';

// The production composition (useSession + routes + generated /api/me), not an injected session:
// after the identity provider redirects back, the user lands on the page they asked for, with no
// detour through /sign-in (review round 1, F1).

const paths: string[] = [];
function PathLog() {
  const location = useLocation();
  if (paths.at(-1) !== location.pathname) paths.push(location.pathname);
  return null;
}

function Session({ children, auth }: { children: React.ReactNode; auth: ReturnType<typeof fakeAuth> }) {
  return <SessionProvider value={useSession(auth)}>{children}</SessionProvider>;
}

describe('landing after sign-in (production session composition)', () => {
  it('goes straight to the return path, never through /sign-in', async () => {
    paths.length = 0;
    let redeemed = 0;
    let user: CurrentUser | null = null; // signed out until the code is redeemed
    const auth = fakeAuth({
      currentUser: async () => user,
      completeSignIn: async () => {
        redeemed += 1;
        await new Promise((r) => setTimeout(r, 30)); // the token exchange is a network round trip
        user = { accessToken: 'token-jordan', subject: 'sub-jordan' };
        return '/billing';
      },
    });
    const api = createApiClient('http://gateway.test', auth, () => '/');
    // StrictMode, as main.tsx: the callback's effect runs twice, and the code is still redeemed once.
    render(
      <StrictMode>
      <QueryClientProvider client={new QueryClient()}>
        <ConfigProvider config={testConfig}>
          <AuthProvider client={auth}>
            <ApiProvider client={api}>
              <MemoryRouter initialEntries={['/auth/callback?code=abc&state=xyz']}>
                <PathLog />
                <Session auth={auth}>
                  <NotInDemoProvider>
                    <App />
                  </NotInDemoProvider>
                </Session>
              </MemoryRouter>
            </ApiProvider>
          </AuthProvider>
        </ConfigProvider>
      </QueryClientProvider>
      </StrictMode>,
    );
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Billing' })).toBeInTheDocument());
    expect(paths).toEqual(['/auth/callback', '/billing']);
    expect(redeemed).toBe(1);
  });
});
