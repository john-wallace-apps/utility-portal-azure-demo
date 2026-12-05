import { useQuery } from '@tanstack/react-query';
import { useApi } from '../api/ApiProvider';
import type { components } from '../api/generated/schema';

// The account reads behind Overview and Billing (NIS-9). The token decides the account: no request
// carries an account id. One query key per read, so Billing reuses the summary Overview fetched.

type Schemas = components['schemas'];
export type AccountSummary = Schemas['AccountSummary'];
export type ActivityItem = Schemas['ActivityItem'];
export type Statement = Schemas['Statement'];
export type Payment = Schemas['Payment'];

/** The feed's page size: the contract's default, sent explicitly as NIS-4 recorded. */
export const ACTIVITY_LIMIT = 20;

export function useAccountSummary() {
  const api = useApi();
  return useQuery({ queryKey: ['account', 'summary'], queryFn: () => api.request<AccountSummary>('GET', '/account/summary') });
}

export function useAccountActivity() {
  const api = useApi();
  return useQuery({
    queryKey: ['account', 'activity', ACTIVITY_LIMIT],
    queryFn: () => api.request<ActivityItem[]>('GET', `/account/activity?limit=${ACTIVITY_LIMIT}`),
  });
}

export function useStatements() {
  const api = useApi();
  return useQuery({ queryKey: ['account', 'statements'], queryFn: () => api.request<Statement[]>('GET', '/account/statements') });
}

export function usePayments() {
  const api = useApi();
  return useQuery({ queryKey: ['account', 'payments'], queryFn: () => api.request<Payment[]>('GET', '/account/payments') });
}
