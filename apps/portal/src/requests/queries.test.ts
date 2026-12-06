import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import { examples } from '../api/generated/mocks';
import { POLL_MS, pollInterval } from './queries';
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
});
