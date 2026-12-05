import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { respondWith } from './generated/mocks';
import { server } from '../test/server';
import { fakeAuth } from '../test/renderApp';
import { ApiError, createApiClient } from './client';

const base = 'http://gateway.test';

describe('the API client', () => {
  it('sends the access token and parses the body', async () => {
    let authHeader: string | null = null;
    server.use(http.get(`${base}/api/me`, ({ request }) => {
      authHeader = request.headers.get('Authorization');
      return HttpResponse.json({ name: 'Jordan Rivera' });
    }));
    const api = createApiClient(`${base}/`, fakeAuth(), () => '/overview');
    expect(await api.request('GET', '/me')).toEqual({ name: 'Jordan Rivera' });
    expect(authHeader).toBe('Bearer token-jordan');
  });

  it('turns problem details into an ApiError', async () => {
    server.use(respondWith('getServiceRequest', '404'));
    const api = createApiClient(base, fakeAuth(), () => '/');
    const error = await api.request('GET', '/service-requests/SR-0').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(404);
    expect((error as ApiError).problem?.title).toBeTruthy();
  });

  it('carries 422 field errors as JSON pointers', async () => {
    server.use(respondWith('createServiceRequest', '422'));
    const api = createApiClient(base, fakeAuth(), () => '/');
    const error = (await api.request('POST', '/service-requests', { body: {} }).catch((e: unknown) => e)) as ApiError;
    expect(error.status).toBe(422);
    expect(error.problem?.errors?.length).toBe(2);
    expect(error.problem?.errors?.[0].pointer).toMatch(/^\//);
  });

  it('on a 401 renews once and retries once', async () => {
    let calls = 0;
    server.use(http.get(`${base}/api/me`, () =>
      ++calls === 1 ? HttpResponse.json({}, { status: 401 }) : HttpResponse.json({ ok: true })));
    const auth = fakeAuth({ renew: vi.fn(async () => true) });
    const api = createApiClient(base, auth, () => '/');
    expect(await api.request('GET', '/me')).toEqual({ ok: true });
    expect(auth.renew).toHaveBeenCalledTimes(1);
    expect(calls).toBe(2);
    expect(auth.signIn).not.toHaveBeenCalled();
  });

  it('a 401 that renewal cannot fix sends the user to sign-in, back to where they were', async () => {
    server.use(http.get(`${base}/api/account/summary`, () => HttpResponse.json({}, { status: 401 })));
    const auth = fakeAuth({ renew: vi.fn(async () => false) });
    const api = createApiClient(base, auth, () => '/billing');
    await expect(api.request('GET', '/account/summary')).rejects.toMatchObject({ status: 401 });
    expect(auth.signIn).toHaveBeenCalledWith('/billing');
  });

  it('never sends an account id it was not given', async () => {
    let url = '';
    server.use(http.get(`${base}/api/account/summary`, ({ request }) => {
      url = request.url;
      return HttpResponse.json({});
    }));
    await createApiClient(base, fakeAuth(), () => '/').request('GET', '/account/summary');
    expect(url).toBe(`${base}/api/account/summary`);
  });
});
