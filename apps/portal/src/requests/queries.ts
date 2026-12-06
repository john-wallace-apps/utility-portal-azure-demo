import { useQuery } from '@tanstack/react-query';
import { useApi } from '../api/ApiProvider';
import { isOpen } from '../format/display';
import type { ServiceRequest } from './timeline';

// The request the status page polls (NIS-11). The token decides the account; the path carries only
// the request id, and another account's id is the server's 404.

export const POLL_MS = 3000;

/**
 * How long until the next poll, or false to stop. Stops at a final status, and on an error with
 * nothing shown (a 404, or a first load that failed: QueryPanel offers the way out). With a request
 * on screen, a failed poll keeps polling, so a blip heals itself under QueryPanel's refresh notice.
 */
export function pollInterval(data: ServiceRequest | undefined, error: unknown): number | false {
  if (data === undefined) return error ? false : POLL_MS;
  return isOpen(data.status) ? POLL_MS : false;
}

export function useServiceRequest(id: string) {
  const api = useApi();
  return useQuery({
    queryKey: ['service-request', id],
    queryFn: () => api.request<ServiceRequest>('GET', `/service-requests/${encodeURIComponent(id)}`),
    refetchInterval: (query) => pollInterval(query.state.data, query.state.error),
  });
}
