import { Box, Button, Card, CardContent, CircularProgress, Container, Stack, Typography } from '@mui/material';
import type { ReactNode } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import { useAuth } from '../auth/auth';

// The session states that are not a screen of their own: loading, refused, no account, not found,
// failed. Every one that a signed-in user can reach offers Sign out, so none is a dead end.

export function LoadingScreen() {
  return (
    <Box role="progressbar" aria-label="Loading" sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '60vh' }}>
      <CircularProgress />
    </Box>
  );
}

function Notice({ title, children, actions }: { title: string; children: ReactNode; actions: ReactNode }) {
  return (
    <Container maxWidth="sm" sx={{ mt: 8 }}>
      <Card>
        <CardContent sx={{ p: 4 }}>
          <Typography variant="h5" component="h1" gutterBottom>{title}</Typography>
          <Typography color="text.secondary" sx={{ mb: 3 }}>{children}</Typography>
          <Stack direction="row" spacing={2}>{actions}</Stack>
        </CardContent>
      </Card>
    </Container>
  );
}

function SignOutButton() {
  const auth = useAuth();
  return <Button variant="outlined" onClick={() => void auth.signOut()}>Sign out</Button>;
}

export function NotAuthorisedPage({ home }: { home: string }) {
  return (
    <Notice title="You don't have access to this page"
      actions={<><Button variant="contained" component={RouterLink} to={home}>Back to your home page</Button><SignOutButton /></>}>
      This page is for a different kind of account. If you think you should have access, contact your administrator.
    </Notice>
  );
}

export function NoAccountPage() {
  return (
    <Notice title="No account is linked to this sign-in" actions={<SignOutButton />}>
      You're signed in, but we couldn't find a utility account for you. Sign out and sign in with the account you use for your service.
    </Notice>
  );
}

export function SessionErrorPage() {
  return (
    <Notice title="We couldn't load your account"
      actions={<><Button variant="contained" onClick={() => window.location.reload()}>Try again</Button><SignOutButton /></>}>
      Something went wrong while loading your details. Try again in a moment.
    </Notice>
  );
}

export function NotFoundPage() {
  return (
    <Notice title="Page not found" actions={<Button variant="contained" component={RouterLink} to="/">Go to your home page</Button>}>
      We couldn't find that page.
    </Notice>
  );
}
