import { Card, CardContent, Container, Typography } from '@mui/material';

// A build without its configuration says which keys are missing, instead of a blank screen.
export function ConfigErrorPage({ missing }: { missing: string[] }) {
  return (
    <Container maxWidth="sm" sx={{ mt: 8 }}>
      <Card>
        <CardContent sx={{ p: 4 }}>
          <Typography variant="h5" component="h1" gutterBottom>The portal isn't configured</Typography>
          <Typography color="text.secondary">This build is missing: {missing.join(', ')}.</Typography>
        </CardContent>
      </Card>
    </Container>
  );
}
