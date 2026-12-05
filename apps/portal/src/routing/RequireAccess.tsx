import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { hasCustomerAccount, homeFor, isOpsAdmin, useSessionState, type Session } from '../auth/session';
import { LoadingScreen, NotAuthorisedPage, SessionErrorPage } from '../pages/StatusPages';

export type Access = 'customer-account' | 'ops-admin';

export function allows(access: Access, s: Session): boolean {
  return access === 'ops-admin' ? isOpsAdmin(s) : hasCustomerAccount(s);
}

// The route guard (class 2 in the UI). It FAILS CLOSED: its children render only for a loaded
// session that has the access; loading shows a spinner, a failed load an error page, signed out
// goes to sign-in, and anything else the not-authorised page. Presentation only: the services and
// the gateway enforce every role on the server.
export function RequireAccess({ access, children }: { access: Access; children: (session: Session) => ReactNode }) {
  const state = useSessionState();
  const location = useLocation();
  switch (state.status) {
    case 'loading':
      return <LoadingScreen />;
    case 'error':
      return <SessionErrorPage />;
    case 'signed-out':
      return <Navigate to="/sign-in" replace state={{ from: location.pathname + location.search }} />;
    case 'ready':
      return allows(access, state.session) ? <>{children(state.session)}</> : <NotAuthorisedPage home={homeFor(state.session)} />;
  }
}

/** "/": send a signed-in user to their own home. */
export function HomeRedirect() {
  const state = useSessionState();
  switch (state.status) {
    case 'loading':
      return <LoadingScreen />;
    case 'error':
      return <SessionErrorPage />;
    case 'signed-out':
      return <Navigate to="/sign-in" replace />;
    case 'ready':
      return <Navigate to={homeFor(state.session)} replace />;
  }
}
