import '@fontsource/roboto/400.css';
import '@fontsource/roboto/500.css';
import '@fontsource/roboto/700.css';
import { CssBaseline, ThemeProvider } from '@mui/material';
import { QueryClientProvider } from '@tanstack/react-query';
import { StrictMode, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { ApiProvider } from './api/ApiProvider';
import { createApiClient } from './api/client';
import { createQueryClient } from './api/queryClient';
import { AuthProvider, type AuthClient } from './auth/auth';
import { createOidcClient } from './auth/oidcClient';
import { SessionProvider } from './auth/session';
import { clearingCacheOnSignOut, useSession } from './auth/useSession';
import { readConfig } from './config';
import { ConfigProvider } from './configContext';
import { NotInDemoProvider } from './feedback/NotInDemo';
import { ConfigErrorPage } from './pages/ConfigErrorPage';
import { theme } from './theme';

const queryClient = createQueryClient();

function Session({ auth, children }: { auth: AuthClient; children: ReactNode }) {
  return <SessionProvider value={useSession(auth)}>{children}</SessionProvider>;
}

async function startDevMocks() {
  // Dev only, and only when asked: a production build drops this branch entirely.
  if (import.meta.env.DEV && import.meta.env.VITE_API_MOCKS === 'true') {
    const { worker } = await import('./mocks/browser');
    await worker.start({ onUnhandledFrame: 'bypass' });
  }
}

function render(body: ReactNode) {
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <QueryClientProvider client={queryClient}>
        <ThemeProvider theme={theme}>
          <CssBaseline />
          {body}
        </ThemeProvider>
      </QueryClientProvider>
    </StrictMode>,
  );
}

const result = readConfig(import.meta.env);
if (!result.ok) {
  render(<ConfigErrorPage missing={result.missing} />);
} else {
  const auth = clearingCacheOnSignOut(createOidcClient(result.config), queryClient);
  const api = createApiClient(result.config.apiBaseUrl, auth, () => window.location.pathname + window.location.search);
  void startDevMocks().then(() =>
    render(
      <ConfigProvider config={result.config}>
        <AuthProvider client={auth}>
          <ApiProvider client={api}>
            <BrowserRouter>
              <Session auth={auth}>
                <NotInDemoProvider>
                  <App />
                </NotInDemoProvider>
              </Session>
            </BrowserRouter>
          </ApiProvider>
        </AuthProvider>
      </ConfigProvider>,
    ),
  );
}
