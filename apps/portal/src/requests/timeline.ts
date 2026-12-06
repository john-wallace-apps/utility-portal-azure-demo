import type { components } from '../api/generated/schema';
import { formatInstant, isOpen, TIMELINE_STEP_TEXT } from '../format/display';

// The status page's timeline rows (NIS-11), a pure function of GET /service-requests/{id}. The
// contract always sends four steps (SUBMITTED, CHECKED, SENT_TO_BILLING, then CONFIRMED or REJECTED);
// the design adds one row the contract does not carry: "Waiting for confirmation", the current row
// while the billing system has the request. Before that point the first step not yet reached is the
// current row itself.

export type ServiceRequest = components['schemas']['ServiceRequest'];
export type RowState = 'done' | 'current' | 'pending' | 'rejected';

export interface TimelineRow {
  key: string;
  label: string;
  note: string;
  state: RowState;
}

const WAITING: TimelineRow = { key: 'waiting', label: 'Waiting for confirmation', note: 'Usually within a few minutes', state: 'current' };

export function timelineRows(sr: ServiceRequest): TimelineRow[] {
  const emailed = sr.details.notifyEmail !== false; // NotifyEmail defaults to true in the contract
  const rows: TimelineRow[] = sr.timeline.map(({ step, at }) => {
    const label = step === 'CONFIRMED' && emailed ? `${TIMELINE_STEP_TEXT[step]} · we'll email you` : TIMELINE_STEP_TEXT[step];
    if (step === 'REJECTED') return { key: step, label, note: at ? formatInstant(at) : '', state: 'rejected' };
    if (!at) return { key: step, label, note: 'Not yet', state: 'pending' };
    return { key: step, label, note: step === 'SUBMITTED' ? `${formatInstant(at)} · from the customer portal` : formatInstant(at), state: 'done' };
  });
  if (!isOpen(sr.status)) return rows;

  const next = rows.findIndex((r) => r.state === 'pending');
  if (next === -1) return rows;
  if (rows[next].key === 'CONFIRMED') return [...rows.slice(0, next), WAITING, ...rows.slice(next)];
  return rows.map((r, i) => (i === next ? { ...r, note: 'In progress', state: 'current' } : r));
}
