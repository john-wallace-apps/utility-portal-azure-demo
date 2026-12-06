import { useQuery } from '@tanstack/react-query';
import { useApi } from '../api/ApiProvider';
import { ApiError } from '../api/client';
import { isOpen } from '../format/display';
import type { ServiceRequest } from './timeline';

// The request the status page polls (NIS-11). The token decides the account; the path carries only
// the request id, and another account's id is the server's 404.

export const POLL_MS = 3000;
/** After this many polls (about 5 min at 3 s) an open request is polled every 30 s (NIS-49 P2). */
export const LONG_OPEN_POLLS = 100;
export const SLOW_POLL_MS = 30_000;

/** An error polling again cannot fix: signed out (401), not allowed (403), or not there (404). */
export function isPermanent(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 401 || error.status === 403 || error.status === 404);
}

/**
 * How long until the next poll, or false to stop. Stops at a final status, on a permanent error
 * (even with a request on screen), and on any error with nothing shown (a first load that failed:
 * QueryPanel offers the way out). With a request on screen, a transient failure keeps polling, so a
 * blip heals itself under QueryPanel's refresh notice. A request open a long time is polled slowly.
 */
export function pollInterval(data: ServiceRequest | undefined, error: unknown, polls = 0): number | false {
  if (isPermanent(error)) return false;
  if (data === undefined) return error ? false : POLL_MS;
  if (!isOpen(data.status)) return false;
  return polls >= LONG_OPEN_POLLS ? SLOW_POLL_MS : POLL_MS;
}

export function useServiceRequest(id: string) {
  const api = useApi();
  return useQuery({
    queryKey: ['service-request', id],
    queryFn: () => api.request<ServiceRequest>('GET', `/service-requests/${encodeURIComponent(id)}`),
    refetchInterval: (query) => pollInterval(query.state.data, query.state.error, query.state.dataUpdateCount),
  });
}
