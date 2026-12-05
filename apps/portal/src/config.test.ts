import { describe, expect, it } from 'vitest';
import { readConfig } from './config';

const full = {
  VITE_API_BASE_URL: 'http://localhost:17000',
  VITE_OIDC_AUTHORITY: 'http://localhost:17001/realms/demo',
  VITE_OIDC_CLIENT_ID: 'portal',
  VITE_OIDC_SCOPES: 'openid profile email',
  VITE_IDP_LABEL: 'Keycloak',
};

describe('readConfig', () => {
  it('reads every key', () => {
    expect(readConfig(full)).toEqual({
      ok: true,
      config: {
        apiBaseUrl: 'http://localhost:17000',
        oidc: { authority: 'http://localhost:17001/realms/demo', clientId: 'portal', scopes: 'openid profile email' },
        identityProviderLabel: 'Keycloak',
      },
    });
  });

  it('names every missing or blank key', () => {
    expect(readConfig({ ...full, VITE_OIDC_CLIENT_ID: '  ', VITE_IDP_LABEL: undefined })).toEqual({
      ok: false,
      missing: ['VITE_OIDC_CLIENT_ID', 'VITE_IDP_LABEL'],
    });
  });
});
