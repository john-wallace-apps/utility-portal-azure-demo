import { Alert, Box, Button, CircularProgress, Grid, TextField, Typography } from '@mui/material';
import { useQuery } from '@tanstack/react-query';
import { useApi } from '../../api/ApiProvider';
import type { components } from '../../api/generated/schema';
import { isAddressComplete, type AddressForm, type FieldErrors } from '../../requests/model';

type CheckResult = components['schemas']['AddressCheckResult'];

/** Street, city, state and ZIP; `prefix` is the body pointer (`/start/address`) its errors are keyed by. */
export function AddressFields({ value, onChange, errors, prefix, streetLabel = 'Street address' }: {
  value: AddressForm;
  onChange: (next: AddressForm) => void;
  errors: FieldErrors;
  prefix: string;
  streetLabel?: string;
}) {
  const field = (key: keyof AddressForm, label: string, xs: number, sm: number) => (
    <Grid size={{ xs, sm }}>
      <TextField
        fullWidth
        label={label}
        value={value[key]}
        onChange={(e) => onChange({ ...value, [key]: e.target.value })}
        error={Boolean(errors[`${prefix}/${key}`])}
        helperText={errors[`${prefix}/${key}`]}
      />
    </Grid>
  );
  return (
    <Grid container spacing={2}>
      {field('line1', streetLabel, 12, 12)}
      {field('city', 'City', 12, 6)}
      {field('state', 'State', 6, 2)}
      {field('postalCode', 'ZIP code', 6, 4)}
    </Grid>
  );
}

/** POST /addresses/check, once the address is complete; cached per address (cleared on sign-out). */
export function useAddressCheck(address: AddressForm) {
  const api = useApi();
  const body = {
    address: { line1: address.line1.trim(), city: address.city.trim(), state: address.state.trim().toUpperCase(), postalCode: address.postalCode.trim() },
  };
  return useQuery({
    queryKey: ['address-check', body.address],
    queryFn: () => api.request<CheckResult>('POST', '/addresses/check', { body }),
    enabled: isAddressComplete(address),
    staleTime: 5 * 60_000,
  });
}

/** The inline result under the address: checking, found, not served, or couldn't check (with RETRY). */
export function AddressCheckResult({ check }: { check: ReturnType<typeof useAddressCheck> }) {
  if (check.fetchStatus === 'idle' && check.status === 'pending') return null; // address not complete yet
  if (check.isFetching && !check.data) {
    return (
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mt: 2 }} role="status">
        <CircularProgress size={16} /> <Typography variant="body2">Checking address…</Typography>
      </Box>
    );
  }
  if (check.isError) {
    return (
      <Alert severity="warning" sx={{ mt: 2 }} action={<Button color="inherit" size="small" onClick={() => void check.refetch()}>Retry</Button>}>
        We couldn't check this address.
      </Alert>
    );
  }
  if (!check.data) return null;
  if (!check.data.serviceable) {
    return <Alert severity="error" sx={{ mt: 2 }}>We don't serve this address. Check the address, or choose another.</Alert>;
  }
  const services = check.data.services.map((s) => s.toLowerCase()).join(' and ');
  return <Alert severity="success" sx={{ mt: 2 }}>Address found in our service area · {services} service available</Alert>;
}
