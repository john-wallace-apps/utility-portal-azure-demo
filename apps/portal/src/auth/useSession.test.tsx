import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { act, render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { MemoryRouter, useNavigate } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ApiProvider, useApi } from '../api/ApiProvider';
import { createApiClient } from '../api/client';
import { respondWith } from '../api/generated/mocks';
import { server } from '../test/server';
import { fakeAuth } from '../test/renderApp';
import type { AuthClient, CurrentUser } from './auth';
import type { SessionState } from './session';
import { clearingCacheOnSignOut, useSession } from './useSession';

const base = 'http://gateway.test';

function Probe({ auth, onState }: { auth: AuthClient; onState: (s: SessionState) => void }) {
  const state = useSession(auth);
  onState(state);
  return <div data-testid="status">{state.status === 'ready' ? `ready:${state.session.name}` : state.status}</div>;
}

function harness(auth: AuthClient, queryClient = new QueryClient(), extra?: ReactNode) {
  const api = createApiClient(base, auth, () => '/');
  const states: SessionState[] = [];
  render(
    <QueryClientProvider client={queryClient}>
      <ApiProvider client={api}>
        <MemoryRouter>
          <Probe auth={auth} onState={(s) => states.push(s)} />
          {extra}
        </MemoryRouter>
      </ApiProvider>
    </QueryClientProvider>,
  );
  return { states, queryClient };
}

describe('useSession', () => {
  it('is signed out with no token, and never calls /me', async () => {
    const me = vi.fn(() => HttpResponse.json({}));
    server.use(http.get(`${base}/api/me`, me));
    harness(fakeAuth({ currentUser: async () => null }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signed-out'));
    expect(me).not.toHaveBeenCalled();
  });

  it('maps GET /api/me into the session', async () => {
    const { states } = harness(fakeAuth());
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('ready:Jordan Rivera'));
    const ready = states.at(-1) as Extract<SessionState, { status: 'ready' }>;
    expect(ready.session).toEqual({
      name: 'Jordan Rivera', givenName: 'Jordan', email: 'j.rivera@example.com', accountId: '0000-1234-56', roles: ['customer'],
    });
  });

  it('maps the ops example: no account, ops-admin', async () => {
    server.use(respondWith('getMe', 'opsAdmin'));
    const { states } = harness(fakeAuth());
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent(/^ready:/));
    const ready = states.at(-1) as Extract<SessionState, { status: 'ready' }>;
    expect(ready.session.accountId).toBeNull();
    expect(ready.session.roles).toEqual(['ops-admin']);
  });

  it('fails closed: a failed /me is an error, never ready', async () => {
    server.use(http.get(`${base}/api/me`, () => HttpResponse.json({ title: 'boom', status: 500, type: 'about:blank' }, { status: 500 })));
    const { states } = harness(fakeAuth());
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('error'));
    expect(states.some((s) => s.status === 'ready')).toBe(false);
  });
});

describe('a signed-in user across a client-side navigation (NIS-8 review R2-1)', () => {
  it('stays ready while the user is re-read, never flashing the loading screen', async () => {
    const jordan: CurrentUser = { accessToken: 'token-jordan', subject: 'sub-jordan' };
    let held = false; // from the navigation on, every read waits until released
    let reads = 0;
    const waiting: (() => void)[] = [];
    const auth = fakeAuth({
      currentUser: () => {
        if (!held) return Promise.resolve(jordan);
        reads += 1;
        return new Promise((resolve) => { waiting.push(() => resolve(jordan)); });
      },
    });
    let go!: (path: string) => void;
    function Navigator() {
      const navigate = useNavigate();
      go = navigate;
      return null;
    }
    const { states } = harness(auth, new QueryClient(), <Navigator />);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent(/^ready:/));
    const firstReady = states.length;
    held = true;
    act(() => go('/billing'));
    await waitFor(() => expect(reads).toBeGreaterThan(0)); // the re-read for the new path is in flight
    expect(screen.getByTestId('status')).toHaveTextContent(/^ready:/);
    await act(async () => waiting.forEach((release) => release()));
    expect(states.slice(firstReady).map((s) => s.status)).not.toContain('loading');
  });
});

describe('cached data never crosses users (class 4 in the UI)', () => {
  // A screen that caches account data under a key with no user in it, as NIS-9's screens will.
  function SummaryProbe() {
    const api = useApi();
    const q = useQuery({ queryKey: ['summary'], queryFn: () => api.request<{ owner: string }>('GET', '/account/summary') });
    return <div data-testid="summary">{q.data?.owner ?? 'none'}</div>;
  }
  function Nav({ go }: { go: (n: (p: string) => void) => void }) {
    const navigate = useNavigate();
    go((p) => navigate(p));
    return null;
  }

  it("when the user changes, user A's cached data is gone before user B sees a screen", async () => {
    let current: CurrentUser = { accessToken: 'token-a', subject: 'sub-a' };
    server.use(http.get(`${base}/api/account/summary`, ({ request }) =>
      HttpResponse.json({ owner: request.headers.get('Authorization') === 'Bearer token-a' ? 'A' : 'B' })));
    let navigate: (p: string) => void = () => {};
    const auth = fakeAuth({ currentUser: async () => current });
    const { queryClient } = harness(auth, new QueryClient(), <><SummaryProbe /><Nav go={(n) => (navigate = n)} /></>);
    await waitFor(() => expect(screen.getByTestId('summary')).toHaveTextContent('A'));

    current = { accessToken: 'token-b', subject: 'sub-b' };
    await act(async () => navigate('/somewhere-else'));
    await waitFor(() => expect(queryClient.getQueryData(['summary'])).not.toEqual({ owner: 'A' }));
    await waitFor(() => expect(screen.getByTestId('summary')).toHaveTextContent('B'));
  });

  it('sign-out empties the query cache before leaving', async () => {
    const queryClient = new QueryClient();
    queryClient.setQueryData(['summary'], { owner: 'A' });
    const order: string[] = [];
    const inner = fakeAuth({ signOut: vi.fn(async () => { order.push(queryClient.getQueryData(['summary']) ? 'still-cached' : 'cleared'); }) });
    await clearingCacheOnSignOut(inner, queryClient).signOut();
    expect(order).toEqual(['cleared']);
  });
});
