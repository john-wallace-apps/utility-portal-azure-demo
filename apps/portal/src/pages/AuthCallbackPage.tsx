import { Button, Card, CardContent, Container, Typography } from '@mui/material';
import { useEffect, useRef, useState } from 'react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/auth';
import { LoadingScreen } from './StatusPages';

// /auth/callback: finish the redirect, then go to the checked return path with `replace`, so the
// authorization code and state never stay in the browser history. A failure (an IdP error, a state
// mismatch) shows a way back to sign-in.
export function AuthCallbackPage() {
  const auth = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);
  const started = useRef(false); // StrictMode runs effects twice; the code can be redeemed once.

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    auth.completeSignIn().then(
      (returnTo) => navigate(returnTo, { replace: true }),
      () => setFailed(true),
    );
  }, [auth, navigate]);

  if (!failed) return <LoadingScreen />;
  return (
    <Container maxWidth="sm" sx={{ mt: 8 }}>
      <Card>
        <CardContent sx={{ p: 4 }}>
          <Typography variant="h5" component="h1" gutterBottom>Sign-in didn't complete</Typography>
          <Typography color="text.secondary" sx={{ mb: 3 }}>The sign-in was cancelled or has expired.</Typography>
          <Button variant="contained" component={RouterLink} to="/sign-in" replace>Try again</Button>
        </CardContent>
      </Card>
    </Container>
  );
}
