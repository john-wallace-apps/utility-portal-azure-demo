import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { API_BASE, examples } from '../../api/generated/mocks';
import { REJECT_REASON_TEXT } from '../../api/generated/rejectReasons';
import type { OpsSettings, WorkItem } from '../../ops/queries';
import { opsAdmin, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// The work queue (NIS-12) against MSW. Flagged: it writes to the CIS (confirm, reject, settings), so
// the decision paths are tested for duplicates and failures, not just the happy path. Loading and the
// refresh-failed notice are QueryPanel's, proven by NIS-11 and NIS-44; here only empty and one error.

const item = examples.getWorkQueue.default.body[0] as unknown as WorkItem; // a contract example (read-only `as const`)
const QUEUE = `${API_BASE}/ops/work-queue`;
const SETTINGS = `${API_BASE}/ops/settings`;

/** A queue that holds `item` until a decision on it succeeds, recording each decision call. */
function statefulQueue(decisionStatus = 200) {
  const calls: { action: string; body: unknown }[] = [];
  let pending = [item];
  server.use(
    http.get(QUEUE, () => HttpResponse.json(pending)),
    http.post(`${QUEUE}/:id/:action`, async ({ params, request }) => {
      const text = await request.text();
      calls.push({ action: String(params.action), body: text ? JSON.parse(text) : undefined });
      if (decisionStatus === 409) pending = []; // auto-confirm got there first
      if (decisionStatus !== 200) {
        return HttpResponse.json({ type: 'about:blank', title: 'x', status: decisionStatus, detail: 'SECRET server detail' },
          { status: decisionStatus, headers: { 'Content-Type': 'application/problem+json' } });
      }
      pending = [];
      return HttpResponse.json({ ...item, status: params.action === 'confirm' ? 'CONFIRMED' : 'REJECTED' });
    }),
  );
  return calls;
}

const open = async () => {
  renderApp('/ops/work-queue', ready(opsAdmin));
  return screen.findByRole('table', { name: 'Pending requests' });
};

describe('WorkQueuePage', () => {
  it('lists the pending item with where and when, in Eastern time', async () => {
    const table = await open();
    const row = within(table).getByText('SR-10482').closest('tr')!;
    expect(within(row).getByText('Move service')).toBeInTheDocument();
    expect(within(row).getByText('0000-1234-56')).toBeInTheDocument();
    expect(within(row).getByText('Dec 4, 9:14 AM')).toBeInTheDocument();
    expect(within(row).getByText('From 42 Elm Street, Columbus · Dec 19')).toBeInTheDocument();
    expect(within(row).getByText('To 118 Lakeview Drive, New Albany · Dec 19')).toBeInTheDocument();
  });

  it('says so when nothing is waiting', async () => {
    server.use(http.get(QUEUE, () => HttpResponse.json([])));
    renderApp('/ops/work-queue', ready(opsAdmin));
    expect(await screen.findByText('No requests waiting.')).toBeInTheDocument();
  });

  it('shows fixed copy when the queue fails to load', async () => {
    server.use(http.get(QUEUE, () => HttpResponse.json({ detail: 'SECRET' }, { status: 500 })));
    renderApp('/ops/work-queue', ready(opsAdmin));
    expect(await screen.findByText("We couldn't load your work queue.")).toBeInTheDocument();
    expect(screen.queryByText(/SECRET/)).not.toBeInTheDocument();
  });

  it('AC #1: Confirm calls the endpoint once, even on a double click, and the row leaves', async () => {
    const calls = statefulQueue();
    await open();
    await userEvent.dblClick(screen.getByRole('button', { name: 'Confirm SR-10482' }));
    expect(await screen.findByText('No requests waiting.')).toBeInTheDocument();
    expect(calls).toEqual([{ action: 'confirm', body: undefined }]);
  });

  it("AC #1, #2: Reject needs a reason, sends the code's canned text, and the row leaves", async () => {
    const calls = statefulQueue();
    await open();
    await userEvent.click(screen.getByRole('button', { name: 'Reject SR-10482' }));
    const dialog = await screen.findByRole('dialog', { name: 'Reject move service request' });
    expect(within(dialog).getByText('From 42 Elm Street, Columbus · Dec 19')).toBeInTheDocument();
    const submit = within(dialog).getByRole('button', { name: 'Reject request' });
    expect(submit).toBeDisabled();
    expect(within(dialog).queryByRole('textbox')).not.toBeInTheDocument(); // no free text, ever (John, NIS-5)

    await userEvent.click(within(dialog).getByRole('combobox', { name: /Reason/ }));
    await userEvent.click(await screen.findByRole('option', { name: 'Date unavailable' }));
    expect(within(dialog).getByText(REJECT_REASON_TEXT.DATE_UNAVAILABLE)).toBeInTheDocument();
    await userEvent.click(submit);

    expect(await screen.findByText('No requests waiting.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(calls).toEqual([{ action: 'reject', body: { reasonCode: 'DATE_UNAVAILABLE', reasonText: REJECT_REASON_TEXT.DATE_UNAVAILABLE } }]);
  });

  it('a 409 (already decided) says so, without server text, and the row leaves', async () => {
    statefulQueue(409);
    await open();
    await userEvent.click(screen.getByRole('button', { name: 'Confirm SR-10482' }));
    expect(await screen.findByText('That request was already decided, so it has left the queue.')).toBeInTheDocument();
    expect(await screen.findByText('No requests waiting.')).toBeInTheDocument();
    expect(screen.queryByText(/SECRET/)).not.toBeInTheDocument();
  });

  it('a failed reject keeps the dialog and the row, with fixed copy, and Cancel gets out', async () => {
    const calls = statefulQueue(500);
    await open();
    await userEvent.click(screen.getByRole('button', { name: 'Reject SR-10482' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('combobox', { name: /Reason/ }));
    await userEvent.click(await screen.findByRole('option', { name: 'Other' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Reject request' }));
    expect(await within(dialog).findByText("We couldn't save that decision. Please try again.")).toBeInTheDocument();
    expect(screen.queryByText(/SECRET/)).not.toBeInTheDocument();
    expect(calls).toHaveLength(1);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(screen.getByText('SR-10482')).toBeInTheDocument();
  });
});

describe('queue polling (NIS-49 P3)', () => {
  // Real time: one poll is 3 s, so each case watches 3.5 s. The 503 case is the control that the
  // window is long enough to see a poll.
  async function getsAfterFirstFailure(status: number) {
    let gets = 0;
    server.use(http.get(QUEUE, () => { gets += 1; return HttpResponse.json({ title: 'x', status, type: 'about:blank' }, { status }); }));
    renderApp('/ops/work-queue', ready(opsAdmin));
    await screen.findByText("We couldn't load your work queue.");
    const first = gets;
    await new Promise((r) => setTimeout(r, 3500));
    return gets - first;
  }

  it('stops polling after a 403 (a permanent error)', async () => {
    expect(await getsAfterFirstFailure(403)).toBe(0);
  }, 10_000);

  it('keeps polling after a 503 (a blip), the control', async () => {
    expect(await getsAfterFirstFailure(503)).toBeGreaterThan(0);
  }, 10_000);
});

describe('a decision in flight (NIS-49 O1)', () => {
  it('the reject dialog cannot be closed while its reject is in flight: Cancel, Escape and the backdrop wait', async () => {
    let release!: () => void;
    server.use(
      http.get(QUEUE, () => HttpResponse.json([item])),
      http.post(`${QUEUE}/:id/reject`, () => new Promise<Response>((r) => {
        release = () => r(HttpResponse.json({ ...item, status: 'REJECTED' }));
      })),
    );
    await open();
    await userEvent.click(screen.getByRole('button', { name: 'Reject SR-10482' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('combobox', { name: /Reason/ }));
    await userEvent.click(await screen.findByRole('option', { name: 'Other' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Reject request' }));
    await waitFor(() => expect(within(dialog).getByRole('button', { name: 'Cancel' })).toBeDisabled());
    within(dialog).getByRole('combobox', { name: /Reason/ }).focus(); // the disabled button dropped focus to the body
    await userEvent.keyboard('{Escape}');
    await userEvent.click(document.querySelector('.MuiBackdrop-root')!);
    await new Promise((r) => setTimeout(r, 0));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    server.use(http.get(QUEUE, () => HttpResponse.json([])));
    release();
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });
});

describe('Auto-confirm (AC #3)', () => {
  beforeEach(() => { renderApp('/ops/work-queue', ready(opsAdmin)); });
  function recordPuts(status = 200) {
    const puts: unknown[] = [];
    server.use(http.put(SETTINGS, async ({ request }) => {
      const body = (await request.json()) as OpsSettings;
      puts.push(body);
      return status === 200 ? HttpResponse.json(body) : HttpResponse.json({ detail: 'SECRET' }, { status });
    }));
    return puts;
  }
  const panel = () => screen.findByRole('region', { name: 'Auto-confirm' });

  it('reflects the stored setting, and the queue says rows confirm on their own', async () => {
    const p = await panel();
    expect(await within(p).findByRole('switch', { name: 'Confirm requests automatically' })).toBeChecked();
    expect(within(p).getByRole('textbox', { name: 'Delay (seconds)' })).toHaveValue('30');
    expect(within(p).getByRole('button', { name: 'Save' })).toBeDisabled();
    expect(await screen.findByText('Auto-confirm is on: requests confirm 30 s after they arrive.')).toBeInTheDocument();
  });

  it('changes it: Save sends both fields and shows Saved from the stored body', async () => {
    const puts = recordPuts();
    const p = await panel();
    await userEvent.click(await within(p).findByRole('switch'));
    expect(within(p).getByText('Unsaved changes')).toBeInTheDocument();
    await userEvent.click(within(p).getByRole('button', { name: 'Save' }));
    expect(await within(await panel()).findByText('Saved')).toBeInTheDocument();
    expect(puts).toEqual([{ autoConfirm: false, autoConfirmDelaySeconds: 30 }]);
    expect(within(await panel()).getByRole('switch')).not.toBeChecked();
    expect(screen.queryByText(/Auto-confirm is on/)).not.toBeInTheDocument();
  });

  it.each(['601', '-1', '2.5', ''])('refuses a delay of "%s" with no PUT', async (value) => {
    const puts = recordPuts();
    const p = await panel();
    const delay = await within(p).findByRole('textbox', { name: 'Delay (seconds)' });
    await userEvent.clear(delay);
    if (value) await userEvent.type(delay, value);
    expect(within(p).getByText('Enter 0 to 600')).toBeInTheDocument();
    expect(within(p).getByRole('button', { name: 'Save' })).toBeDisabled();
    await userEvent.type(delay, '{Enter}');
    expect(puts).toEqual([]);
  });

  it('the form is locked while a save is in flight, so an edit cannot reset it (NIS-49 O2)', async () => {
    let release!: () => void;
    server.use(http.put(SETTINGS, async ({ request }) => {
      const body = (await request.json()) as OpsSettings;
      return new Promise<Response>((r) => { release = () => r(HttpResponse.json(body)); });
    }));
    const p = await panel();
    await userEvent.click(await within(p).findByRole('switch'));
    await userEvent.click(within(p).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(within(p).getByRole('switch')).toBeDisabled());
    expect(within(p).getByRole('textbox', { name: 'Delay (seconds)' })).toBeDisabled();
    release();
    expect(await within(await panel()).findByText('Saved')).toBeInTheDocument();
  });

  it('a failed save keeps the values, with fixed copy', async () => {
    recordPuts(500);
    const p = await panel();
    const delay = await within(p).findByRole('textbox', { name: 'Delay (seconds)' });
    await userEvent.clear(delay);
    await userEvent.type(delay, '45');
    await userEvent.click(within(p).getByRole('button', { name: 'Save' }));
    expect(await within(p).findByText("We couldn't save the settings. Please try again.")).toBeInTheDocument();
    expect(delay).toHaveValue('45');
    expect(screen.queryByText(/SECRET/)).not.toBeInTheDocument();
  });
});
