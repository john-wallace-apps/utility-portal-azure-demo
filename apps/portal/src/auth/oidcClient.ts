import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';
import type { PortalConfig } from '../config';
import type { AuthClient } from './auth';
import { safeReturnTo } from './returnTo';

// Authorization Code + PKCE with oidc-client-ts (both are the library's defaults). Tokens live in
// sessionStorage (the default; counsel 2026-12-05): a reload keeps the session for a live demo.
// Renewal uses refresh tokens, so there is no silent-renew page. Library logging stays off: at
// debug level it can print profile claims.
//
// Renewal is on demand only, and single-flight (NIS-38): an expired user read by currentUser()
// (every API call reads it first) and a 401 share one refresh-token request, so a provider that
// rotates refresh tokens never sees the same one spent twice. The library's automaticSilentRenew
// timer is OFF: it renewed outside this path, so sign-out could not wait for it, and a renewal
// landing after removeUser left a live token stored (NIS-38 review round 2, F1).

export function createOidcClient(config: PortalConfig, origin: string = window.location.origin): AuthClient {
  const manager = new UserManager({
    authority: config.oidc.authority,
    client_id: config.oidc.clientId,
    scope: config.oidc.scopes,
    redirect_uri: `${origin}/auth/callback`,
    post_logout_redirect_uri: `${origin}/`,
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
    automaticSilentRenew: false,
  });

  let inFlight: Promise<User | null> | null = null;
  function renewUser(): Promise<User | null> {
    inFlight ??= manager.signinSilent().catch(() => null).finally(() => { inFlight = null; });
    return inFlight;
  }
  const toCurrent = (user: User) => ({ accessToken: user.access_token, subject: user.profile.sub });

  return {
    async signIn(returnTo) {
      await manager.signinRedirect({ state: { returnTo: safeReturnTo(returnTo, origin) } });
    },
    async completeSignIn() {
      const user = await manager.signinRedirectCallback();
      const state = user.state as { returnTo?: unknown } | undefined;
      return safeReturnTo(state?.returnTo, origin);
    },
    async signOut() {
      // A renewal still in flight would store a fresh user AFTER removeUser (the library stores on
      // response), and that token would outlive the sign-out in sessionStorage. Let it land first.
      await inFlight;
      const user = await manager.getUser();
      await manager.removeUser();
      await manager.signoutRedirect({ id_token_hint: user?.id_token });
    },
    async currentUser() {
      const user = await manager.getUser();
      if (!user) return null;
      if (!user.expired) return toCurrent(user);
      // Expired but refreshable (a reload late in the session): renew before reporting signed out.
      if (!user.refresh_token) return null;
      const renewed = await renewUser();
      return renewed && !renewed.expired ? toCurrent(renewed) : null;
    },
    async renew() {
      return (await renewUser()) !== null;
    },
  };
}
