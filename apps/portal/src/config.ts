// The portal's configuration, read once from build-time VITE_* variables (NIS-8 plan revision 1).
// The same keys are set per stack locally (the repo-root .env) and by the Azure build (Entra's
// values), so switching identity provider is configuration only. Nothing here is a secret: the
// portal is a public PKCE client and everything in the bundle is readable by anyone.

export interface PortalConfig {
  apiBaseUrl: string;
  oidc: { authority: string; clientId: string; scopes: string };
  /** Shown on the sign-in button: "Microsoft" in Azure, "Keycloak" locally. */
  identityProviderLabel: string;
}

export type ConfigResult = { ok: true; config: PortalConfig } | { ok: false; missing: string[] };

type Env = Partial<Record<string, string | undefined>>;

export function readConfig(env: Env): ConfigResult {
  const keys = [
    'VITE_API_BASE_URL',
    'VITE_OIDC_AUTHORITY',
    'VITE_OIDC_CLIENT_ID',
    'VITE_OIDC_SCOPES',
    'VITE_IDP_LABEL',
  ] as const;
  const missing = keys.filter((k) => !env[k]?.trim());
  if (missing.length > 0) return { ok: false, missing };
  const v = (k: (typeof keys)[number]) => env[k]!.trim();
  return {
    ok: true,
    config: {
      apiBaseUrl: v('VITE_API_BASE_URL'),
      oidc: { authority: v('VITE_OIDC_AUTHORITY'), clientId: v('VITE_OIDC_CLIENT_ID'), scopes: v('VITE_OIDC_SCOPES') },
      identityProviderLabel: v('VITE_IDP_LABEL'),
    },
  };
}
