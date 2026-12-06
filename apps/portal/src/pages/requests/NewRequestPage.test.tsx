import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { API_BASE, examples, respondWith } from '../../api/generated/mocks';
import { localToday } from '../../requests/model';
import { customer, ready, renderApp } from '../../test/renderApp';
import { server } from '../../test/server';

// The wizard against MSW (the generated contract mocks). Submits go to a recording handler, so each
// test can count the POSTs and read the Idempotency-Key and body each one carried.

const created = examples.createServiceRequest.default.body;
// The status page's heading, "<Type> service · <id>" (NIS-11); MSW serves one example request.
const STATUS_HEADING = /^(Start|Stop|Move) service · SR-\d+$/;

function future(days: number) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return localToday(d);
}
const DATE = future(14);

interface Sent {
  key: string | null;
  body: Record<string, unknown>;
}

/** Answers POST /service-requests with `responses` in turn (the last one repeats), recording each call. */
function recordSubmits(...responses: (() => Response | Promise<Response>)[]) {
  const sent: Sent[] = [];
  server.use(
    http.post(`${API_BASE}/service-requests`, async ({ request }) => {
      sent.push({ key: request.headers.get('Idempotency-Key'), body: (await request.json()) as Record<string, unknown> });
      return responses[Math.min(sent.length - 1, responses.length - 1)]();
    }),
  );
  return sent;
}
const accepted = () => HttpResponse.json(created, { status: 202 });
const problem = (status: number, extra: object = {}) => () =>
  HttpResponse.json({ type: 'about:blank', title: 'x', status, ...extra }, { status, headers: { 'Content-Type': 'application/problem+json' } });

async function chooseType(user: ReturnType<typeof userEvent.setup>, title: RegExp) {
  await user.click(await screen.findByRole('radio', { name: title }));
  await user.click(screen.getByRole('button', { name: 'Continue' }));
}

async function fillAddress(user: ReturnType<typeof userEvent.setup>, street = '118 Lakeview Drive', zip = '43054') {
  await user.type(screen.getByLabelText('Street address'), street);
  await user.type(screen.getByLabelText('City'), 'New Albany');
  await user.type(screen.getByLabelText('State'), 'OH');
  await user.type(screen.getByLabelText('ZIP code'), zip);
}

const setDate = (label: string, value = DATE) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

/** Move: type, details with the address check, review. Leaves the wizard on review, authorized. */
async function moveToReview(user: ReturnType<typeof userEvent.setup>) {
  renderApp('/requests/new', ready(customer));
  await chooseType(user, /Move service/);
  expect(await screen.findByDisplayValue('42 Elm Street, Columbus, OH 43215')).toBeInTheDocument();
  setDate('Stop date');
  await fillAddress(user);
  setDate('Start date');
  expect(await screen.findByText(/Address found in our service area · gas service available/)).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Continue to review' }));
  await screen.findByRole('heading', { name: 'Review your request' });
  await user.click(screen.getByRole('checkbox', { name: /I'm authorized/ }));
}

describe('NewRequestPage', () => {
  it('Move: validates, checks the address, reviews and submits once, then opens the status page', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(accepted);
    await moveToReview(user);

    const review = screen.getByRole('main');
    expect(within(review).getByText('Move service')).toBeInTheDocument();
    expect(within(review).getByText('118 Lakeview Drive, New Albany, OH 43054')).toBeInTheDocument();
    expect(within(review).getByText('42 Elm Street, Columbus, OH 43215')).toBeInTheDocument();
    expect(within(review).getByText(customer.email)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    expect(await screen.findByRole('heading', { level: 1, name: STATUS_HEADING })).toBeInTheDocument();
    expect(sent).toHaveLength(1);
    expect(sent[0].key).toMatch(/^[0-9a-f-]{36}$/);
    expect(sent[0].body).toEqual({
      type: 'MOVE',
      stop: { serviceAddressId: 'SA-0001', date: DATE },
      start: { address: { line1: '118 Lakeview Drive', city: 'New Albany', state: 'OH', postalCode: '43054' }, date: DATE },
      notifyEmail: true,
    });
    expect(JSON.stringify(sent[0].body)).not.toContain(customer.accountId!); // the token carries the account
  });

  it('guard (a): a double click sends ONE request with one key', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(async () => {
      await delay(50);
      return accepted();
    });
    await moveToReview(user);
    const submit = screen.getByRole('button', { name: 'Submit request' });
    // Both clicks in one act: React does not re-render between them, so the button is still enabled
    // for the second click and only the in-flight ref can stop it.
    act(() => {
      submit.click();
      submit.click();
    });
    await screen.findByRole('heading', { level: 1, name: STATUS_HEADING });
    expect(sent).toHaveLength(1);
  });

  it('guard (b): RETRY after a 503 resends the same body with the same key', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(problem(503), accepted);
    await moveToReview(user);
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    expect(await screen.findByText(/couldn't confirm your request went through/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    await screen.findByRole('heading', { level: 1, name: STATUS_HEADING });
    expect(sent.map((s) => s.key)).toEqual([sent[0].key, sent[0].key]);
    expect(sent[1].body).toEqual(sent[0].body);
  });

  it('guard (f): after an unknown outcome the key is pinned, even when the body is edited', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(() => HttpResponse.error(), accepted);
    await moveToReview(user);
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    await screen.findByText(/couldn't confirm your request went through/);
    await user.click(screen.getByRole('button', { name: 'Back' }));
    setDate('Start date', future(21));
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    await user.click(await screen.findByRole('button', { name: 'Submit request' }));
    await screen.findByRole('heading', { level: 1, name: STATUS_HEADING });
    expect(sent).toHaveLength(2);
    expect(sent[1].body).not.toEqual(sent[0].body);
    expect(sent[1].key).toBe(sent[0].key);
  });

  it('guard (c): an edit after a 422 is a new body with a NEW key, and the 422 lands on its field', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(
      problem(422, { detail: 'Some fields need attention.', errors: [{ pointer: '/start/date', message: 'That start date is unavailable.' }] }),
      accepted,
    );
    await moveToReview(user);
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    expect(await screen.findAllByText('That start date is unavailable.')).toHaveLength(2); // the alert and the field
    expect(screen.getByLabelText('Start date')).toHaveAttribute('aria-invalid', 'true');
    setDate('Start date', future(21));
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    await user.click(await screen.findByRole('button', { name: 'Submit request' }));
    await screen.findByRole('heading', { level: 1, name: STATUS_HEADING });
    expect(sent[1].key).not.toBe(sent[0].key);
  });

  it('a 409 says why and starts the wizard over, with a fresh key', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(problem(409), accepted);
    await moveToReview(user);
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    expect(await screen.findByText(/already submitted with different details; start a new request/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'New service request' })).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /Move service/ })).not.toBeChecked();
    expect(sent).toHaveLength(1);
  });

  // jsdom never submits a form natively, so the querySelector line is the guard; the rest checks Enter does nothing.
  it('guard (g): a 409 after an unknown outcome says the earlier request went through, never "start a new request"', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(() => HttpResponse.error(), problem(409));
    await moveToReview(user);
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    await screen.findByText(/couldn't confirm your request went through/);
    await user.click(screen.getByRole('button', { name: 'Back' }));
    setDate('Start date', future(21));
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    await user.click(await screen.findByRole('button', { name: 'Submit request' }));
    expect(await screen.findByText(/Your earlier request went through/)).toBeInTheDocument();
    expect(screen.queryByText(/start a new request/)).toBeNull();
    expect(screen.queryByRole('button', { name: /Submit request|Retry/ })).toBeNull();
    expect(screen.getByRole('link', { name: 'Go to overview' })).toBeInTheDocument();
    expect(sent).toHaveLength(2);
  });

  it('guard (e): there is no <form>, so Enter in a field sends nothing', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(accepted);
    const { container } = renderApp('/requests/new', ready(customer));
    await chooseType(user, /Start service/);
    await fillAddress(user);
    await user.type(screen.getByLabelText('Contact phone'), '(614) 555-0142{Enter}');
    expect(container.querySelector('form')).toBeNull();
    expect(sent).toHaveLength(0);
    expect(screen.getByRole('heading', { name: 'Start service' })).toBeInTheDocument();
  });

  it('Start: shows each field error, and refuses an address outside the service area', async () => {
    const user = userEvent.setup();
    server.use(respondWith('checkAddress', 'notServiceable'));
    renderApp('/requests/new', ready(customer));
    await chooseType(user, /Start service/);
    expect(screen.getByText(/billed to your existing account 0000-1234-56/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    expect(screen.getByText('Enter a street address.')).toBeInTheDocument();
    expect(screen.getByText('Choose a start date.')).toBeInTheDocument();
    expect(screen.getByText('Enter a contact phone.')).toBeInTheDocument();

    await fillAddress(user, '9 Far Away Road', '99999');
    setDate('Start date');
    await user.type(screen.getByLabelText('Contact phone'), '(614) 555-0142');
    expect(await screen.findByText(/We don't serve this address/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    expect(screen.queryByRole('heading', { name: 'Review your request' })).toBeNull();
  });

  it('Start: a failed address check says so and can be retried', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      http.post(`${API_BASE}/addresses/check`, () => (++calls === 1 ? problem(503)() : HttpResponse.json({ serviceable: true, services: ['GAS'] }))),
    );
    renderApp('/requests/new', ready(customer));
    await chooseType(user, /Start service/);
    await fillAddress(user);
    expect(await screen.findByText("We couldn't check this address.")).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText(/Address found in our service area/)).toBeInTheDocument();
    expect(screen.getByText('Service: Gas')).toBeInTheDocument();
  });

  it('Stop: needs the final reading, then submits the contract body', async () => {
    const user = userEvent.setup();
    const sent = recordSubmits(accepted);
    renderApp('/requests/new', ready(customer));
    await chooseType(user, /^Stop service/);
    await screen.findByDisplayValue('42 Elm Street, Columbus, OH 43215');
    setDate('Stop date');
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    expect(screen.getByText('Choose how the final reading is taken.')).toBeInTheDocument();
    await user.click(screen.getByRole('radio', { name: /Read it remotely/ }));
    await user.click(screen.getByRole('button', { name: 'Continue to review' }));
    await screen.findByRole('heading', { name: 'Review your request' });
    expect(screen.getByText('Read remotely')).toBeInTheDocument();
    await user.click(screen.getByRole('checkbox', { name: /I'm authorized/ }));
    await user.click(screen.getByRole('button', { name: 'Submit request' }));
    await screen.findByRole('heading', { level: 1, name: STATUS_HEADING });
    expect(sent[0].body).toEqual({
      type: 'STOP', stop: { serviceAddressId: 'SA-0001', date: DATE }, finalBill: { delivery: 'EMAIL' }, finalReading: 'REMOTE', notifyEmail: true,
    });
  });

  it('Stop with no active service explains and offers another type', async () => {
    const user = userEvent.setup();
    server.use(http.get(`${API_BASE}/account/service-addresses`, () => HttpResponse.json([])));
    renderApp('/requests/new', ready(customer));
    await chooseType(user, /^Stop service/);
    expect(await screen.findByText(/no active service on your account to stop/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '← Change request type' }));
    expect(screen.getByRole('heading', { name: 'New service request' })).toBeInTheDocument();
  });

  it('step 1 needs a type, shows the new-account banner, and CANCEL goes to the overview', async () => {
    const user = userEvent.setup();
    renderApp('/requests/new', ready(customer));
    expect(screen.getByText(/brand-new account isn't available online in this demo/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    expect(screen.getByText('Choose a request type.')).toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: 'Cancel' }));
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: /^Good (morning|afternoon|evening), Jordan$/ })).toBeInTheDocument());
  });

  it('SUBMIT waits for the authorization box', async () => {
    const user = userEvent.setup();
    recordSubmits(accepted);
    await moveToReview(user);
    await user.click(screen.getByRole('checkbox', { name: /I'm authorized/ })); // untick
    expect(screen.getByRole('button', { name: 'Submit request' })).toBeDisabled();
  });
});
