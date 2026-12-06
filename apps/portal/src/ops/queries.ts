import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../api/ApiProvider';
import type { components } from '../api/generated/schema';
import { REJECT_REASON_TEXT } from '../api/generated/rejectReasons';
import { isPermanent, POLL_MS } from '../requests/queries';

// The Mock CIS work queue and its settings (NIS-12), all ops-admin only: the route guard decides who
// sees the screen, the server's 403 decides who gets the data (NIS-17 AC #1, NIS-16).

export type WorkItem = components['schemas']['WorkItem'];
export type OpsSettings = components['schemas']['OpsSettings'];
export type RejectReasonCode = components['schemas']['RejectReasonCode'];

const QUEUE_KEY = ['ops', 'work-queue'] as const;
const SETTINGS_KEY = ['ops', 'settings'] as const;

/** Every 3 s like the status page; stops on a permanent error (401, 403, 404), never on a blip (NIS-49 P3). */
export function queuePollInterval(error: unknown): number | false {
  return isPermanent(error) ? false : POLL_MS;
}

/** The PENDING items, oldest first, refreshed every 3 s like the status page. */
export function useWorkQueue() {
  const api = useApi();
  return useQuery({
    queryKey: QUEUE_KEY,
    queryFn: () => api.request<WorkItem[]>('GET', '/ops/work-queue'),
    refetchInterval: (query) => queuePollInterval(query.state.error),
  });
}

/**
 * Confirm or reject one item. A reject sends the code and the code's canned customer text, generated
 * from the rejected event's schema: the clerk never types text (John, NIS-5). Settled either way, the
 * queue is refetched, so a decided row leaves and an already-decided one (409) disappears too.
 */
export function useDecision() {
  const api = useApi();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (decision: { requestId: string } & ({ action: 'confirm' } | { action: 'reject'; reasonCode: RejectReasonCode })) => {
      const path = `/ops/work-queue/${encodeURIComponent(decision.requestId)}/${decision.action}`;
      return decision.action === 'confirm'
        ? api.request<WorkItem>('POST', path)
        : api.request<WorkItem>('POST', path, { body: { reasonCode: decision.reasonCode, reasonText: REJECT_REASON_TEXT[decision.reasonCode] } });
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: QUEUE_KEY }),
  });
}

export function useOpsSettings() {
  const api = useApi();
  return useQuery({ queryKey: SETTINGS_KEY, queryFn: () => api.request<OpsSettings>('GET', '/ops/settings') });
}

/** PUT replaces both fields; the 200 body is the stored settings, so it goes straight into the cache. */
export function useSaveOpsSettings() {
  const api = useApi();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (settings: OpsSettings) => api.request<OpsSettings>('PUT', '/ops/settings', { body: settings }),
    onSuccess: (stored) => queryClient.setQueryData(SETTINGS_KEY, stored),
  });
}

// ---- Payment file runs (NIS-13): read-only, no polling. A nightly file; TanStack's focus refetch
// (queryClient defaults) refreshes the page when the clerk comes back to the tab. ----

export type PaymentRun = components['schemas']['PaymentRun'];
export type QuarantinedRow = components['schemas']['QuarantinedRow'];
export type DeadLetterSummary = components['schemas']['DeadLetterSummary'];

export function usePaymentRuns() {
  const api = useApi();
  return useQuery({ queryKey: ['ops', 'payment-runs'], queryFn: () => api.request<PaymentRun[]>('GET', '/ops/payment-runs') });
}

/** One run's quarantined rows; off until a run is chosen. */
export function useQuarantinedRows(runId: string | undefined) {
  const api = useApi();
  return useQuery({
    queryKey: ['ops', 'quarantine', runId],
    queryFn: () => api.request<QuarantinedRow[]>('GET', `/ops/payment-runs/${encodeURIComponent(runId!)}/quarantine`),
    enabled: runId !== undefined,
  });
}

export function useDeadLetterSummary() {
  const api = useApi();
  return useQuery({ queryKey: ['ops', 'dead-letters'], queryFn: () => api.request<DeadLetterSummary>('GET', '/ops/dead-letters/summary') });
}
