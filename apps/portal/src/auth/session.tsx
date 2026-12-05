import { createContext, useContext, type ReactNode } from 'react';

// The portal's own view of the signed-in user. Phase B fills it from GET /api/me (the one place
// the API shape touches it); until then tests provide it directly. There is NO fallback or mock
// session in production code (NIS-8 plan revision 6): with no provider value the state is
// "loading", and the guards show a spinner, never a page.

export const ROLE_OPS_ADMIN = 'ops-admin';
export const ROLE_CUSTOMER = 'customer';

export interface Session {
  name: string;
  givenName: string;
  email: string;
  accountId: string | null;
  roles: string[];
}

export type SessionState =
  | { status: 'loading' }
  | { status: 'signed-out' }
  | { status: 'error' }
  | { status: 'ready'; session: Session };

const SessionContext = createContext<SessionState>({ status: 'loading' });

export function SessionProvider({ value, children }: { value: SessionState; children: ReactNode }) {
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSessionState(): SessionState {
  return useContext(SessionContext);
}

export function isOpsAdmin(s: Session): boolean {
  return s.roles.includes(ROLE_OPS_ADMIN);
}

/** D2 (NIS-4): customer screens need the customer role AND an account on the token. */
export function hasCustomerAccount(s: Session): boolean {
  return s.roles.includes(ROLE_CUSTOMER) && s.accountId !== null;
}

/** The user's own home: their account, else the ops console, else the "no account" page. */
export function homeFor(s: Session): string {
  if (hasCustomerAccount(s)) return '/overview';
  if (isOpsAdmin(s)) return '/ops/payment-files';
  return '/no-account';
}

export function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return '?';
  const first = parts[0][0];
  const last = parts.length > 1 ? parts[parts.length - 1][0] : '';
  return (first + last).toUpperCase();
}
