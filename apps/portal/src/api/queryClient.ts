import { QueryClient } from '@tanstack/react-query';
import { ApiError } from './client';

// The portal's query defaults (NIS-44), one home. A 4xx is an answer, not a blip: retrying it only
// delays the screen that explains it (a 404 notice took about 7 s behind three backoff retries), and
// a retried 401 called signIn again each time. A 5xx or a network failure gets one more try.

/**
 * TanStack's `retry` callback. TanStack passes the failures counted BEFORE this one (0 on the first
 * failure: query-core retryer.js increments after asking), so `< 1` is exactly one retry.
 */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status < 500) return false;
  return failureCount < 1;
}

export function createQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: { queries: { retry: shouldRetry } } });
}
