import { QueryObserver } from '@tanstack/react-query';
import { describe, expect, it } from 'vitest';
import { ApiError } from './client';
import { createQueryClient, shouldRetry } from './queryClient';

// The production query defaults (NIS-44): a 4xx is never retried; a 5xx or a network failure is
// retried once. Counted through a real QueryClient, because TanStack's failureCount starts at 0 (a
// unit test on shouldRetry alone once agreed with a wrong reading of it; the browser drive caught it).

/** Runs one query on the production client and returns how many times its queryFn was called. */
async function callsUntilSettled(error: unknown): Promise<number> {
  const client = createQueryClient();
  let calls = 0;
  const observer = new QueryObserver(client, {
    queryKey: ['probe'],
    queryFn: () => { calls++; return Promise.reject(error); },
    retryDelay: 0,
  });
  await new Promise<void>((resolve) => {
    const stop = observer.subscribe((result) => { if (result.isError) { stop(); resolve(); } });
  });
  return calls;
}

describe('production query defaults', () => {
  it.each([400, 401, 403, 404, 409, 422, 429])('never retries a %i', async (status) => {
    expect(await callsUntilSettled(new ApiError(status, null))).toBe(1);
  });

  it.each([500, 502, 503])('retries a %i once', async (status) => {
    expect(await callsUntilSettled(new ApiError(status, null))).toBe(2);
  });

  it('retries a network failure once', async () => {
    expect(await callsUntilSettled(new TypeError('Failed to fetch'))).toBe(2);
  });

  it('createQueryClient uses shouldRetry', () => {
    expect(createQueryClient().getDefaultOptions().queries?.retry).toBe(shouldRetry);
  });
});
