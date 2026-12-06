import { beforeEach, describe, expect, it, vi } from 'vitest';
import { testConfig } from '../test/renderApp';

// The real client against a mocked UserManager: what it asks the library to do.
const calls: string[] = [];
const manager = {
  settings: undefined as unknown,
  signinRedirect: vi.fn(async () => { calls.push('signinRedirect'); }),
  signinRedirectCallback: vi.fn(async () => ({ state: { returnTo: '//evil.example' } })),
  getUser: vi.fn(async (): Promise<{ id_token: string; access_token: string; expired: boolean; refresh_token?: string; profile: { sub: string } } | null> =>
    ({ id_token: 'id-token-1', access_token: 'access-1', expired: false, profile: { sub: 'sub-1' } })),
  signinSilent: vi.fn(async () => ({}) as unknown),
  removeUser: vi.fn(async () => { calls.push('removeUser'); }),
  expiring: [] as (() => void)[],
  events: { addAccessTokenExpiring: vi.fn((cb: () => void) => { manager.expiring.push(cb); }) },
  signoutRedirect: vi.fn(async () => { calls.push('signoutRedirect'); }),
};
vi.mock('oidc-client-ts', () => ({
  UserManager: vi.fn(function (this: unknown, settings: unknown) { manager.settings = settings; return manager; }),
  WebStorageStateStore: vi.fn(function () { return {}; }),
}));

const { createOidcClient } = await import('./oidcClient');
const origin = 'https://portal.example.test';

const signedIn = { id_token: 'id-token-1', access_token: 'access-1', expired: false, profile: { sub: 'sub-1' } };
const refreshable = { ...signedIn, refresh_token: 'rt' };
beforeEach(() => {
  calls.length = 0;
  manager.expiring.length = 0;
  vi.clearAllMocks();
  // Reset the per-test queues too (mockResolvedValueOnce left unused must not leak into the next test).
  manager.getUser.mockReset().mockImplementation(async () => signedIn);
  manager.signinSilent.mockReset().mockImplementation(async () => ({}));
});

describe('createOidcClient', () => {
  it('configures code flow redirects on this origin, with no client secret', () => {
    createOidcClient(testConfig, origin);
    expect(manager.settings).toMatchObject({
      authority: testConfig.oidc.authority,
      client_id: 'portal',
      redirect_uri: `${origin}/auth/callback`,
      post_logout_redirect_uri: `${origin}/`,
    });
    expect(manager.settings).not.toHaveProperty('client_secret');
  });

  it('turns off the library renewal timer, so every renewal is one sign-out waits for (review round 2, F1)', () => {
    createOidcClient(testConfig, origin);
    expect(manager.settings).toMatchObject({ automaticSilentRenew: false });
  });

  it('carries a checked return path in the OIDC state, never an off-site one', async () => {
    const client = createOidcClient(testConfig, origin);
    await client.signIn('https://evil.example/');
    expect(manager.signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/' } });
    await client.signIn('/billing');
    expect(manager.signinRedirect).toHaveBeenLastCalledWith({ state: { returnTo: '/billing' } });
  });

  it('checks the return path coming back from the identity provider too', async () => {
    const client = createOidcClient(testConfig, origin);
    expect(await client.completeSignIn()).toBe('/');
  });

  it('sign-out forgets the local user first, then ends the provider session with the id token', async () => {
    const client = createOidcClient(testConfig, origin);
    await client.signOut();
    expect(calls).toEqual(['removeUser', 'signoutRedirect']);
    expect(manager.signoutRedirect).toHaveBeenCalledWith({ id_token_hint: 'id-token-1' });
  });

  it('gives the access token (never the id token) and subject, and nothing once expired', async () => {
    const client = createOidcClient(testConfig, origin);
    expect(await client.currentUser()).toEqual({ accessToken: 'access-1', subject: 'sub-1' });
    manager.getUser.mockResolvedValueOnce({ id_token: 'x', access_token: 'old', expired: true, profile: { sub: 'sub-1' } });
    expect(await client.currentUser()).toBeNull();
  });

  it('an expired user with a refresh token is renewed, not reported signed out (F3)', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValueOnce({ id_token: 'x', access_token: 'old', expired: true, refresh_token: 'rt', profile: { sub: 'sub-1' } });
    manager.signinSilent.mockResolvedValueOnce({ access_token: 'access-2', expired: false, profile: { sub: 'sub-1' } });
    expect(await client.currentUser()).toEqual({ accessToken: 'access-2', subject: 'sub-1' });
    expect(manager.signinSilent).toHaveBeenCalledTimes(1);
  });

  it('an expired user is signed out when there is no refresh token or the renewal fails', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValueOnce({ id_token: 'x', access_token: 'old', expired: true, profile: { sub: 'sub-1' } });
    expect(await client.currentUser()).toBeNull();
    expect(manager.signinSilent).not.toHaveBeenCalled();
    manager.getUser.mockResolvedValueOnce({ id_token: 'x', access_token: 'old', expired: true, refresh_token: 'rt', profile: { sub: 'sub-1' } });
    manager.signinSilent.mockRejectedValueOnce(new Error('invalid_grant'));
    expect(await client.currentUser()).toBeNull();
  });

  it('concurrent renewals share one token request, and the next renewal starts a new one (F4)', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue(refreshable);
    let finish!: (u: unknown) => void;
    manager.signinSilent.mockImplementationOnce(() => new Promise((r) => { finish = r; }));
    const both = Promise.all([client.renew(), client.renew()]);
    await vi.waitFor(() => expect(manager.signinSilent).toHaveBeenCalled());
    finish({ access_token: 'access-2', expired: false, profile: { sub: 'sub-1' } });
    expect(await both).toEqual([true, true]);
    expect(manager.signinSilent).toHaveBeenCalledTimes(1);
    expect(await client.renew()).toBe(true);
    expect(manager.signinSilent).toHaveBeenCalledTimes(2);
  });

  it('a failed shared renewal fails every waiter and does not stick', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue(refreshable);
    manager.signinSilent.mockRejectedValueOnce(new Error('invalid_grant'));
    expect(await Promise.all([client.renew(), client.renew()])).toEqual([false, false]);
    expect(manager.signinSilent).toHaveBeenCalledTimes(1);
    expect(await client.renew()).toBe(true);
  });

  it('sign-out waits for a renewal in flight, so the renewed user cannot be stored after it is removed (review F1)', async () => {
    const client = createOidcClient(testConfig, origin);
    let finish!: () => void;
    // The library stores the renewed user when the token response lands (_useRefreshToken → storeUser).
    manager.signinSilent.mockImplementationOnce(() => new Promise((r) => {
      finish = () => { calls.push('storeUser'); r({ access_token: 'access-2', expired: false, profile: { sub: 'sub-1' } }); };
    }));
    manager.getUser.mockResolvedValue(refreshable);
    const renewal = client.renew();
    await vi.waitFor(() => expect(manager.signinSilent).toHaveBeenCalled()); // in flight
    const signOut = client.signOut();
    await Promise.resolve();
    finish();
    await Promise.all([renewal, signOut]);
    expect(calls).toEqual(['storeUser', 'removeUser', 'signoutRedirect']);
  });

  it('a renewal asked for in the same task as sign-out never starts (review round 3, F2)', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue({ id_token: 'x', access_token: 'old', expired: true, refresh_token: 'rt', profile: { sub: 'sub-1' } });
    // Either order, in one task: the read reaches renewUser() only after sign-out has begun.
    const read = client.currentUser();
    const signOut = client.signOut();
    const late = client.currentUser();
    expect(await Promise.all([read, late])).toEqual([null, null]);
    await signOut;
    expect(manager.signinSilent).not.toHaveBeenCalled();
    expect(calls).toEqual(['removeUser', 'signoutRedirect']);
  });

  it('renews shortly before the access token expires, through the shared renewal (review round 3, F3)', async () => {
    createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue({ ...signedIn, refresh_token: 'rt' });
    expect(manager.expiring).toHaveLength(1);
    manager.expiring[0]();
    manager.expiring[0]();
    await vi.waitFor(() => expect(manager.signinSilent).toHaveBeenCalledTimes(1));
  });

  it('does not renew before expiry without a refresh token, or once sign-out has begun', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.expiring[0](); // signedIn holds no refresh token
    await new Promise((r) => setTimeout(r, 0));
    expect(manager.signinSilent).not.toHaveBeenCalled();
    manager.getUser.mockResolvedValue({ ...signedIn, refresh_token: 'rt' });
    const signOut = client.signOut();
    manager.expiring[0]();
    await signOut;
    await new Promise((r) => setTimeout(r, 0));
    expect(manager.signinSilent).not.toHaveBeenCalled();
  });

  it('bounds every renewal with a timeout, so sign-out cannot wait forever on it (NIS-49 A1)', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue(refreshable);
    await client.renew();
    expect(manager.signinSilent).toHaveBeenCalledWith({ silentRequestTimeoutInSeconds: 10 });
    // The token POST is bounded by the call's timeout; the discovery fetch before it (the first renewal
    // after a reload) by the settings' requestTimeoutInSeconds (review round 1, F1).
    expect(manager.settings).toMatchObject({ requestTimeoutInSeconds: 10 });
  });

  it('renew without a stored refresh token is false at once, with no iframe fallback (NIS-49 A2)', async () => {
    const client = createOidcClient(testConfig, origin);
    expect(await client.renew()).toBe(false); // signedIn holds no refresh token
    manager.getUser.mockResolvedValueOnce(null);
    expect(await client.renew()).toBe(false);
    expect(manager.signinSilent).not.toHaveBeenCalled();
  });

  it('a failing pre-expiry renewal is tried once per access token, not on every re-armed event (NIS-49 A3)', async () => {
    createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue(refreshable);
    manager.signinSilent.mockRejectedValue(new Error('invalid_grant'));
    for (let i = 0; i < 5; i++) {
      manager.expiring[0]();
      await new Promise((r) => setTimeout(r, 0));
    }
    expect(manager.signinSilent).toHaveBeenCalledTimes(1);
    manager.getUser.mockResolvedValue({ ...refreshable, access_token: 'access-2' }); // a new token: one new try
    manager.expiring[0]();
    await vi.waitFor(() => expect(manager.signinSilent).toHaveBeenCalledTimes(2));
  });

  it('sign-in does nothing once sign-out has begun, so a late 401 cannot undo it (NIS-49 A4)', async () => {
    const client = createOidcClient(testConfig, origin);
    const signOut = client.signOut();
    await client.signIn('/billing');
    await signOut;
    expect(manager.signinRedirect).not.toHaveBeenCalled();
    expect(calls).toEqual(['removeUser', 'signoutRedirect']);
  });

  it('renew reports whether a silent renewal worked', async () => {
    const client = createOidcClient(testConfig, origin);
    manager.getUser.mockResolvedValue(refreshable);
    expect(await client.renew()).toBe(true);
    manager.signinSilent.mockRejectedValueOnce(new Error('no refresh token'));
    expect(await client.renew()).toBe(false);
  });
});
