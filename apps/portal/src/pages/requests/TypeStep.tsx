import { Alert, Box, Card, FormControlLabel, Radio, RadioGroup, Typography } from '@mui/material';
import type { RequestType } from '../../requests/model';

export const TYPE_TITLES: Record<RequestType, string> = { START: 'Start service', STOP: 'Stop service', MOVE: 'Move service' };

const TYPES: { type: RequestType; description: string }[] = [
  { type: 'START', description: 'Add gas service at another address on your account.' },
  { type: 'STOP', description: 'End service at an address and get a final bill.' },
  { type: 'MOVE', description: 'Stop service here and start it at your new address in one request.' },
];

export function TypeStep({ value, onChange, error }: { value: RequestType | null; onChange: (t: RequestType) => void; error: boolean }) {
  return (
    <>
      <Typography variant="h6" component="h2" id="request-type-label" sx={{ mb: 2 }}>What do you need?</Typography>
      <RadioGroup aria-labelledby="request-type-label" value={value ?? ''} onChange={(e) => onChange(e.target.value as RequestType)}>
        {TYPES.map(({ type, description }) => (
          <Card key={type} variant="outlined" sx={{ mb: 2, borderColor: value === type ? 'primary.main' : undefined }}>
            <FormControlLabel
              value={type} control={<Radio />} sx={{ m: 0, p: 2, width: '100%', alignItems: 'flex-start' }}
              label={
                <Box>
                  <Typography sx={{ fontWeight: 500 }}>{TYPE_TITLES[type]}</Typography>
                  <Typography variant="body2" color="text.secondary">{description}</Typography>
                </Box>
              }
            />
          </Card>
        ))}
      </RadioGroup>
      {error && <Alert severity="error" sx={{ mb: 2 }}>Choose a request type.</Alert>}
      <Alert severity="info" role="status">
        Opening a brand-new account isn't available online in this demo. Start service here adds an address to your existing account.
      </Alert>
    </>
  );
}
