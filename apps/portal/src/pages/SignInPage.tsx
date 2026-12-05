import { Box, Button, Card, Divider, Stack, Typography } from '@mui/material';
import { useState } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/auth';
import { homeFor, useSessionState } from '../auth/session';
import { usePortalConfig } from '../configContext';
import { useNotInDemo } from '../feedback/NotInDemo';
import { BrandMark } from '../layout/AppHeader';

// The design's sign-in screen. The button names the configured identity provider, so the copy is
// true in both places (Microsoft Entra ID in Azure, Keycloak locally).
export function SignInPage() {
  const auth = useAuth();
  const state = useSessionState();
  const { identityProviderLabel } = usePortalConfig();
  const notInDemo = useNotInDemo();
  const location = useLocation();
  const [failed, setFailed] = useState(false);

  if (state.status === 'ready') return <Navigate to={homeFor(state.session)} replace />;

  const from = (location.state as { from?: unknown } | null)?.from;
  const signIn = () => {
    setFailed(false);
    auth.signIn(typeof from === 'string' ? from : '/').catch(() => setFailed(true));
  };

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', flexWrap: 'wrap', bgcolor: 'background.default' }}>
      <Box sx={{ flex: '1 1 420px', bgcolor: 'primary.main', color: '#fff', p: { xs: 4, md: '64px 56px' },
        display: 'flex', flexDirection: 'column', justifyContent: 'space-between', gap: 6 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <BrandMark size={32} />
          <Typography component="span" sx={{ fontSize: 20, fontWeight: 500 }}>Demo Utility Co.</Typography>
        </Box>
        <Stack spacing={2.5} sx={{ maxWidth: 460 }}>
          <Typography component="h1" sx={{ fontSize: { xs: 32, md: 40 }, lineHeight: 1.15, fontWeight: 500 }}>
            Your service, bills and payments in one place
          </Typography>
          <Typography sx={{ fontSize: 17, lineHeight: 1.6, color: '#E3F2FD' }}>
            Start, stop or move service online, follow every request as it moves through our systems, and see
            payments the day after they post.
          </Typography>
        </Stack>
        <Typography sx={{ fontSize: 13, color: '#BBDEFB' }}>Demo build · not a real utility</Typography>
      </Box>
      <Box sx={{ flex: '1 1 420px', display: 'flex', alignItems: 'center', justifyContent: 'center', p: '48px 24px' }}>
        <Card sx={{ width: '100%', maxWidth: 400, p: '40px 36px' }}>
          <Stack spacing={3}>
            <Stack spacing={1}>
              <Typography component="h2" sx={{ fontSize: 24, fontWeight: 500 }}>Sign in</Typography>
              <Typography color="text.secondary">Use your utility account to continue.</Typography>
            </Stack>
            <Button variant="contained" size="large" onClick={signIn} sx={{ height: 48 }}>
              Sign in with {identityProviderLabel}
            </Button>
            {failed && (
              <Typography role="alert" color="error" variant="body2">
                We couldn't reach the sign-in service. Try again in a moment.
              </Typography>
            )}
            <Divider sx={{ color: 'text.secondary', fontSize: 13 }}>or</Divider>
            <Button variant="outlined" size="large" onClick={notInDemo} sx={{ height: 48 }}>Create an account</Button>
            <Typography variant="body2" color="text.secondary">
              Sign-in is handled by Microsoft Entra ID. In local development the same button goes to Keycloak.
            </Typography>
          </Stack>
        </Card>
      </Box>
    </Box>
  );
}
