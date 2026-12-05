import { beforeEach, describe, expect, it, vi } from 'vitest';
import { testConfig } from '../test/renderApp';

// The real client against a mocked UserManager: what it asks the library to do.
const calls: string[] = [];
const manager = {
  settings: undefined as unknown,
  signinRedirect: vi.fn(async () => { calls.push('signinRedirect'); }),
  signinRedirectCallback: vi.fn(async () => ({ state: { returnTo: '//evil.example' } })),
  getUser: vi.fn(async () => ({ id_token: 'id-token-1', access_token: 'access-1', expired: false, profile: { sub: 'sub-1' } })),
  signinSilent: vi.fn(async () => ({}) as unknown),
  removeUser: vi.fn(async () => { calls.push('removeUser'); }),
  signoutRedirect: vi.fn(async () => { calls.push('signoutRedirect'); }),
};
vi.mock('oidc-client-ts', () => ({
  UserManager: vi.fn(function (this: unknown, settings: unknown) { manager.settings = settings; return manager; }),
  WebStorageStateStore: vi.fn(function () { return {}; }),
}));

const { createOidcClient } = await import('./oidcClient');
const origin = 'https://portal.example.test';

beforeEach(() => { calls.length = 0; vi.clearAllMocks(); });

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

  it('renew reports whether a silent renewal worked', async () => {
    const client = createOidcClient(testConfig, origin);
    expect(await client.renew()).toBe(true);
    manager.signinSilent.mockRejectedValueOnce(new Error('no refresh token'));
    expect(await client.renew()).toBe(false);
  });
});
