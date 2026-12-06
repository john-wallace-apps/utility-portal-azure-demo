import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import { POLL_MS } from '../requests/queries';
import { queuePollInterval } from './queries';

// When the ops work queue polls (NIS-49 P3, from NIS-12 review F3).

describe('queuePollInterval', () => {
  it('polls every 3 s, and through a transient error', () => {
    expect(queuePollInterval(null)).toBe(POLL_MS);
    expect(queuePollInterval(new ApiError(503, null))).toBe(POLL_MS);
    expect(queuePollInterval(new TypeError('Failed to fetch'))).toBe(POLL_MS);
  });

  it('stops on a permanent error: signed out, not allowed, or gone', () => {
    for (const status of [401, 403, 404]) expect(queuePollInterval(new ApiError(status, null))).toBe(false);
  });
});
