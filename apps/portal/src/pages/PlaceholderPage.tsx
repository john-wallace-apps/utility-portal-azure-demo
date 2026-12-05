import { Card, CardContent, Container, Typography } from '@mui/material';

// A route's screen before its card builds it (NIS-9 to NIS-13 replace these).
export function PlaceholderPage({ title, card }: { title: string; card: string }) {
  return (
    <Container maxWidth="md" sx={{ mt: 6 }}>
      <Card>
        <CardContent>
          <Typography variant="h5" component="h1" gutterBottom>{title}</Typography>
          <Typography color="text.secondary">This screen arrives with {card}.</Typography>
        </CardContent>
      </Card>
    </Container>
  );
}
