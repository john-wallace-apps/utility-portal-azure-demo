import { createContext, useContext, type ReactNode } from 'react';
import type { components } from '../api/generated/schema';

// The portal's own view of the signed-in user, filled from GET /api/me by fromMe() (the one place
// the API shape touches it; useSession.ts loads it). Tests provide it directly. There is NO fallback or mock
// session in production code (NIS-8 plan revision 6): with no provider value the state is
// "loading", and the guards show a spinner, never a page.

type Me = components['schemas']['Me'];
/** The role values come from the ratified contract's enum, so a renamed role fails to compile. */
export type Role = Me['roles'][number];
export const ROLE_OPS_ADMIN: Role = 'ops-admin';
export const ROLE_CUSTOMER: Role = 'customer';

export interface Session {
  name: string;
  givenName: string;
  email: string;
  accountId: string | null;
  roles: Role[];
}

export function fromMe(me: Me): Session {
  return { name: me.name, givenName: me.givenName, email: me.email, accountId: me.accountId, roles: [...me.roles] };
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
