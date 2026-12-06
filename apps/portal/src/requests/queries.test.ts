import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import { examples } from '../api/generated/mocks';
import { isPermanent, LONG_OPEN_POLLS, POLL_MS, pollInterval, SLOW_POLL_MS } from './queries';
import type { ServiceRequest } from './timeline';

// When the status page polls (AC #2: it stops at a final status).

const sentToBilling = examples.getServiceRequest.sentToBilling.body as unknown as ServiceRequest; // a contract example (read-only `as const`)
const withStatus = (status: ServiceRequest['status']) => ({ ...sentToBilling, status });

describe('pollInterval', () => {
  it('polls every 3 s while the request is open', () => {
    for (const status of ['SUBMITTED', 'CHECKED', 'SENT_TO_BILLING'] as const) expect(pollInterval(withStatus(status), null)).toBe(POLL_MS);
    expect(POLL_MS).toBe(3000);
  });

  it('stops at CONFIRMED and at REJECTED', () => {
    expect(pollInterval(withStatus('CONFIRMED'), null)).toBe(false);
    expect(pollInterval(withStatus('REJECTED'), null)).toBe(false);
  });

  it('keeps polling after a failed poll while a request is shown (a blip heals itself)', () => {
    expect(pollInterval(sentToBilling, new ApiError(503, null))).toBe(POLL_MS);
  });

  it('stops on an error with nothing shown: a 404, or a first load that failed', () => {
    expect(pollInterval(undefined, new ApiError(404, null))).toBe(false);
    expect(pollInterval(undefined, new TypeError('Failed to fetch'))).toBe(false);
  });

  it('stops on a permanent 4xx even with a request on screen (NIS-49 P1)', () => {
    for (const status of [401, 403, 404]) expect(pollInterval(sentToBilling, new ApiError(status, null))).toBe(false);
    expect(pollInterval(sentToBilling, new ApiError(429, null))).toBe(POLL_MS); // throttled: try again
  });

  it('slows to every 30 s once a request has stayed open a long time, and never stops while open (NIS-49 P2)', () => {
    expect(pollInterval(sentToBilling, null, LONG_OPEN_POLLS - 1)).toBe(POLL_MS);
    expect(pollInterval(sentToBilling, null, LONG_OPEN_POLLS)).toBe(SLOW_POLL_MS);
    expect(pollInterval(withStatus('CONFIRMED'), null, LONG_OPEN_POLLS)).toBe(false);
    expect(SLOW_POLL_MS).toBe(30_000);
  });
});

describe('isPermanent', () => {
  it('is true for 401, 403 and 404 only', () => {
    expect([400, 401, 403, 404, 409, 429, 500, 503].filter((s) => isPermanent(new ApiError(s, null)))).toEqual([401, 403, 404]);
    expect(isPermanent(new TypeError('Failed to fetch'))).toBe(false);
    expect(isPermanent(null)).toBe(false);
  });
});
