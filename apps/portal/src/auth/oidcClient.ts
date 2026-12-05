import { UserManager, WebStorageStateStore } from 'oidc-client-ts';
import type { PortalConfig } from '../config';
import type { AuthClient } from './auth';
import { safeReturnTo } from './returnTo';

// Authorization Code + PKCE with oidc-client-ts (both are the library's defaults). Tokens live in
// sessionStorage (the default; counsel 2026-12-05): a reload keeps the session for a live demo.
// Renewal relies on refresh tokens (automaticSilentRenew is the default), so there is no
// silent-renew page. Library logging stays off: at debug level it can print profile claims.

export function createOidcClient(config: PortalConfig, origin: string = window.location.origin): AuthClient {
  const manager = new UserManager({
    authority: config.oidc.authority,
    client_id: config.oidc.clientId,
    scope: config.oidc.scopes,
    redirect_uri: `${origin}/auth/callback`,
    post_logout_redirect_uri: `${origin}/`,
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  });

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
      const user = await manager.getUser();
      await manager.removeUser();
      await manager.signoutRedirect({ id_token_hint: user?.id_token });
    },
    async currentUser() {
      const user = await manager.getUser();
      return user && !user.expired ? { accessToken: user.access_token, subject: user.profile.sub } : null;
    },
    async renew() {
      try {
        return (await manager.signinSilent()) !== null;
      } catch {
        return false;
      }
    },
  };
}
