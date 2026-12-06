import { describe, expect, it } from 'vitest';
import { examples } from '../api/generated/mocks';
import { timelineRows, type ServiceRequest } from './timeline';

// The timeline rows for each status, from the contract's examples (and two derived from them: the
// contract's CHECKED example is not generated, and SUBMITTED has none).

const sentToBilling = examples.getServiceRequest.sentToBilling.body as unknown as ServiceRequest; // a contract example (read-only `as const`)
const confirmed = examples.getServiceRequest.confirmed.body as unknown as ServiceRequest; // a contract example (read-only `as const`)
const rejected = examples.getServiceRequest.rejected.body as unknown as ServiceRequest; // a contract example (read-only `as const`)

const at = (sr: ServiceRequest, status: ServiceRequest['status'], reached: number): ServiceRequest => ({
  ...sr, status, timeline: sr.timeline.map((s, i) => ({ ...s, at: i < reached ? s.at : null })),
});
const summary = (sr: ServiceRequest) => timelineRows(sr).map((r) => `${r.state}: ${r.label} | ${r.note}`);

describe('timelineRows', () => {
  it('SENT_TO_BILLING: three done, then the design\'s waiting row, then Confirmed not yet', () => {
    expect(summary(sentToBilling)).toEqual([
      'done: Submitted | Dec 4, 9:14 AM · from the customer portal',
      'done: Address and dates checked | Dec 4, 9:14 AM',
      'done: Sent to billing system | Dec 4, 9:15 AM',
      'current: Waiting for confirmation | Usually within a few minutes',
      'pending: Confirmed · we\'ll email you | Not yet',
    ]);
  });

  it('CONFIRMED: four done, no current row', () => {
    expect(summary(confirmed)).toEqual([
      'done: Submitted | Dec 4, 9:14 AM · from the customer portal',
      'done: Address and dates checked | Dec 4, 9:14 AM',
      'done: Sent to billing system | Dec 4, 9:15 AM',
      'done: Confirmed · we\'ll email you | Dec 4, 9:16 AM',
    ]);
  });

  it('REJECTED: three done, then the rejected step with its time (the reason is the page\'s Alert)', () => {
    expect(summary(rejected).at(-1)).toBe('rejected: Rejected by billing system | Dec 4, 9:16 AM');
    expect(timelineRows(rejected).filter((r) => r.state === 'current')).toEqual([]);
  });

  it('SUBMITTED and CHECKED: the first step not yet reached is the current row', () => {
    expect(summary(at(sentToBilling, 'SUBMITTED', 1)).slice(1)).toEqual([
      'current: Address and dates checked | In progress',
      'pending: Sent to billing system | Not yet',
      'pending: Confirmed · we\'ll email you | Not yet',
    ]);
    expect(summary(at(sentToBilling, 'CHECKED', 2))[2]).toBe('current: Sent to billing system | In progress');
  });

  it('drops "· we\'ll email you" when the customer asked for no email', () => {
    const quiet = { ...confirmed, details: { ...confirmed.details, notifyEmail: false } } as ServiceRequest;
    expect(timelineRows(quiet).at(-1)?.label).toBe('Confirmed');
  });
});
