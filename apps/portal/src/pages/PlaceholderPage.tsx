import { Card, CardContent, Container, Typography } from '@mui/material';

export function PlaceholderPage() {
  return (
    <Container maxWidth="sm" sx={{ mt: 6 }}>
      <Card>
        <CardContent>
          <Typography variant="h5" component="h1" gutterBottom>
            Your account portal is on its way
          </Typography>
          <Typography color="text.secondary">
            Sign in, billing and service requests arrive with the next cards.
          </Typography>
        </CardContent>
      </Card>
    </Container>
  );
}
