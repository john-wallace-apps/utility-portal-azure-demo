import '@fontsource/roboto/400.css';
import '@fontsource/roboto/500.css';
import '@fontsource/roboto/700.css';
import { CssBaseline, ThemeProvider } from '@mui/material';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { StrictMode, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { AuthProvider, type AuthClient } from './auth/auth';
import { createOidcClient } from './auth/oidcClient';
import { SessionProvider } from './auth/session';
import { useSessionFromAuth } from './auth/useSessionFromAuth';
import { readConfig } from './config';
import { ConfigProvider } from './configContext';
import { NotInDemoProvider } from './feedback/NotInDemo';
import { ConfigErrorPage } from './pages/ConfigErrorPage';
import { theme } from './theme';

const queryClient = new QueryClient();

function Session({ client, children }: { client: AuthClient; children: ReactNode }) {
  return <SessionProvider value={useSessionFromAuth(client)}>{children}</SessionProvider>;
}

const result = readConfig(import.meta.env);
let body: ReactNode;
if (!result.ok) {
  body = <ConfigErrorPage missing={result.missing} />;
} else {
  const client = createOidcClient(result.config);
  body = (
    <ConfigProvider config={result.config}>
      <AuthProvider client={client}>
        <BrowserRouter>
          <Session client={client}>
            <NotInDemoProvider>
              <App />
            </NotInDemoProvider>
          </Session>
        </BrowserRouter>
      </AuthProvider>
    </ConfigProvider>
  );
}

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
