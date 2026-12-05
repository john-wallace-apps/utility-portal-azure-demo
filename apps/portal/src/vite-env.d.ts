/// <reference types="vite/client" />

// Build-time configuration (src/config.ts reads and validates it). No secrets: the portal is a
// public PKCE client and the bundle is readable by anyone.
interface ImportMetaEnv {
  /** The gateway origin (nginx locally, APIM in Azure). */
  readonly VITE_API_BASE_URL?: string;
  /** The OIDC issuer: the Keycloak realm locally, the Entra tenant in Azure. */
  readonly VITE_OIDC_AUTHORITY?: string;
  readonly VITE_OIDC_CLIENT_ID?: string;
  /** Space-separated; in Azure it must include the API scope. */
  readonly VITE_OIDC_SCOPES?: string;
  /** The sign-in button's provider name: "Microsoft" or "Keycloak". */
  readonly VITE_IDP_LABEL?: string;
  /** Dev only: "true" serves the API from the generated mocks (src/mocks/browser.ts). */
  readonly VITE_API_MOCKS?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
