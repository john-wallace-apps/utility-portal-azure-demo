import { createContext, useContext, type ReactNode } from 'react';

// Sign-in and sign-out, behind a small port so screens and tests never touch oidc-client-ts.
// The real client is ./oidcClient.ts; tests pass a fake.

export interface AuthClient {
  /** Start the Authorization Code + PKCE redirect; `returnTo` rides in the OIDC state. */
  signIn(returnTo: string): Promise<void>;
  /** Finish the redirect on /auth/callback; resolves to the checked return path. */
  completeSignIn(): Promise<string>;
  /** Forget the local user, then end the identity provider's session too. */
  signOut(): Promise<void>;
  /** The current access token, or null when signed out. */
  accessToken(): Promise<string | null>;
}

const AuthContext = createContext<AuthClient | null>(null);

export function AuthProvider({ client, children }: { client: AuthClient; children: ReactNode }) {
  return <AuthContext.Provider value={client}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthClient {
  const client = useContext(AuthContext);
  if (!client) throw new Error('useAuth outside AuthProvider');
  return client;
}
