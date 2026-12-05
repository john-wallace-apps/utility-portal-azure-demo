import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import type { AuthClient } from './auth';
import type { SessionState } from './session';

// Phase A: signed out when there is no token; with a token, "loading" until Phase B loads the
// session from GET /api/me (NIS-4). Fails closed: a token alone never grants a screen.
export function useSessionFromAuth(client: AuthClient): SessionState {
  const [state, setState] = useState<SessionState>({ status: 'loading' });
  const location = useLocation();
  useEffect(() => {
    let live = true;
    client.accessToken().then(
      (token) => live && setState(token ? { status: 'loading' } : { status: 'signed-out' }),
      () => live && setState({ status: 'error' }),
    );
    return () => { live = false; };
  }, [client, location.pathname]);
  return state;
}
