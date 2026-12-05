import { useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { useApi } from '../api/ApiProvider';
import type { components } from '../api/generated/schema';
import type { AuthClient, CurrentUser } from './auth';
import { fromMe, type SessionState } from './session';

type Me = components['schemas']['Me'];

// The session: no token → signed out; a token → GET /api/me → ready. Fails closed: a token alone
// never grants a screen, and a failed /me is an error page, never a guess.
//
// Cached data never crosses users (class 4 in the UI): /me is keyed by the token's subject, and
// when the subject changes (or the user signs out) every cached query is reset, so the next
// user's screens can only show data fetched with their own token. On a change of user it is
// resetQueries, not clear: clear() empties the cache but a mounted screen keeps showing the data it
// already has, while reset wipes every query's data and makes mounted screens refetch.
export function useSession(auth: AuthClient): SessionState {
  const api = useApi();
  const queryClient = useQueryClient();
  const location = useLocation();
  const [user, setUser] = useState<CurrentUser | null | undefined>(undefined);
  const [authFailed, setAuthFailed] = useState(false);
  const lastSubject = useRef<string | null>(null);

  useEffect(() => {
    let live = true;
    auth.currentUser().then(
      (current) => {
        if (!live) return;
        const subject = current?.subject ?? null;
        if (lastSubject.current !== null && lastSubject.current !== subject) void queryClient.resetQueries();
        lastSubject.current = subject;
        setUser(current);
      },
      () => live && setAuthFailed(true),
    );
    return () => { live = false; };
  }, [auth, queryClient, location.pathname]);

  const me = useQuery({
    queryKey: ['me', user?.subject],
    queryFn: () => api.request<Me>('GET', '/me'),
    enabled: !!user,
    retry: false,
    staleTime: Infinity,
  });

  if (authFailed) return { status: 'error' };
  if (user === undefined) return { status: 'loading' };
  if (user === null) return { status: 'signed-out' };
  if (me.isError) return { status: 'error' };
  if (!me.data) return { status: 'loading' };
  return { status: 'ready', session: fromMe(me.data) };
}

/** Sign-out also empties the query cache, before the redirect to the identity provider. */
export function clearingCacheOnSignOut(auth: AuthClient, queryClient: QueryClient): AuthClient {
  return {
    ...auth,
    async signOut() {
      queryClient.clear();
      await auth.signOut();
    },
  };
}
