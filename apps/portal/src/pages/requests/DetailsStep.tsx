import {
  Alert, Box, Checkbox, FormControl, FormControlLabel, FormHelperText, InputLabel, MenuItem, Radio, RadioGroup, Select, TextField, Typography,
} from '@mui/material';
import { useQuery } from '@tanstack/react-query';
import { useEffect, type ReactNode } from 'react';
import { useApi } from '../../api/ApiProvider';
import type { components } from '../../api/generated/schema';
import { formatAddress, type FieldErrors, type WizardForm } from '../../requests/model';
import { AddressCheckResult, AddressFields, useAddressCheck } from './AddressFields';

type ServiceAddress = components['schemas']['ServiceAddress'];

export interface DetailsProps {
  form: WizardForm;
  update: (patch: Partial<WizardForm>) => void;
  errors: FieldErrors;
  email: string;
  accountId: string;
  /** The address check for the start address, owned by the page so CONTINUE can read it. */
  check: ReturnType<typeof useAddressCheck>;
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box component="section" sx={{ mb: 4 }}>
      <Typography variant="h6" component="h2" sx={{ mb: 2 }}>{title}</Typography>
      {children}
    </Box>
  );
}

function DateField({ label, value, onChange, error }: { label: string; value: string; onChange: (v: string) => void; error?: string }) {
  return (
    <TextField
      type="date" label={label} value={value} onChange={(e) => onChange(e.target.value)}
      error={Boolean(error)} helperText={error} sx={{ mt: 2, minWidth: 220 }} slotProps={{ inputLabel: { shrink: true } }}
    />
  );
}

/** GET /account/service-addresses, ACTIVE only (the ones that can be stopped). */
export function useActiveServiceAddresses() {
  const api = useApi();
  return useQuery({
    queryKey: ['service-addresses'],
    queryFn: () => api.request<ServiceAddress[]>('GET', '/account/service-addresses'),
    select: (all) => all.filter((a) => a.status === 'ACTIVE'),
  });
}

/** The address to stop: read-only when there is one, a select when there are several. */
function StopAddress({ form, update, errors, label }: Pick<DetailsProps, 'form' | 'update' | 'errors'> & { label: string }) {
  const addresses = useActiveServiceAddresses();
  const only = addresses.data?.length === 1 ? addresses.data[0] : null;
  useEffect(() => {
    if (only && form.stopAddressId !== only.id) update({ stopAddressId: only.id });
  }, [only, form.stopAddressId, update]);

  if (addresses.isPending) return <Typography variant="body2">Loading your service addresses…</Typography>;
  if (addresses.isError) return <Alert severity="warning">We couldn't load your service addresses. Go back and try again.</Alert>;
  if (addresses.data.length === 0) {
    return <Alert severity="info">There is no active service on your account to stop. Choose another request type.</Alert>;
  }
  if (only) return <TextField fullWidth label={label} value={formatAddress(only.address)} slotProps={{ input: { readOnly: true } }} />;
  const error = errors['/stop/serviceAddressId'];
  return (
    <FormControl fullWidth error={Boolean(error)}>
      <InputLabel id="stop-address-label">{label}</InputLabel>
      <Select labelId="stop-address-label" label={label} value={form.stopAddressId} onChange={(e) => update({ stopAddressId: e.target.value })}>
        {addresses.data.map((a) => <MenuItem key={a.id} value={a.id}>{formatAddress(a.address)}</MenuItem>)}
      </Select>
      {error && <FormHelperText>{error}</FormHelperText>}
    </FormControl>
  );
}

function StartAddress({ form, update, errors, check }: Pick<DetailsProps, 'form' | 'update' | 'errors' | 'check'>) {
  return (
    <>
      <AddressFields value={form.startAddress} onChange={(startAddress) => update({ startAddress })} errors={errors} prefix="/start/address" />
      <AddressCheckResult check={check} />
    </>
  );
}

function NotifyEmail({ form, update, email }: Pick<DetailsProps, 'form' | 'update' | 'email'>) {
  return (
    <FormControlLabel
      control={<Checkbox checked={form.notifyEmail} onChange={(e) => update({ notifyEmail: e.target.checked })} />}
      label={`Email me at ${email} as this request moves along`}
    />
  );
}

function RadioOption({ value, label, hint }: { value: string; label: string; hint: string }) {
  return (
    <FormControlLabel
      value={value} control={<Radio />} sx={{ alignItems: 'flex-start', mb: 1 }}
      label={<Box><Typography>{label}</Typography><Typography variant="body2" color="text.secondary">{hint}</Typography></Box>}
    />
  );
}

export function StartDetails(p: DetailsProps) {
  const { form, update, errors } = p;
  return (
    <>
      <Section title="Where do you need service?"><StartAddress {...p} /></Section>
      <Section title="When should it start?">
        <DateField label="Start date" value={form.startDate} onChange={(startDate) => update({ startDate })} error={errors['/start/date']} />
        {p.check.data?.serviceable && (
          <Typography sx={{ mt: 2 }}>Service: {p.check.data.services.map((s) => s.charAt(0) + s.slice(1).toLowerCase()).join(', ')}</Typography>
        )}
      </Section>
      <Section title="If we need to get to the meter">
        <TextField
          fullWidth label="Contact phone" value={form.phone} onChange={(e) => update({ phone: e.target.value })}
          error={Boolean(errors['/meterAccess/phone'])} helperText={errors['/meterAccess/phone']} sx={{ mb: 2 }}
        />
        <TextField
          fullWidth multiline minRows={2} label="Access notes (optional)" value={form.notes} onChange={(e) => update({ notes: e.target.value })}
          error={Boolean(errors['/meterAccess/notes'])} helperText={errors['/meterAccess/notes']}
        />
      </Section>
      <Alert severity="info" role="status" sx={{ mb: 2 }}>This address will be billed to your existing account {p.accountId}.</Alert>
      <NotifyEmail {...p} />
    </>
  );
}

export function StopDetails(p: DetailsProps) {
  const { form, update, errors } = p;
  return (
    <>
      <Section title="Stop service at">
        <StopAddress {...p} label="Service address" />
        <DateField label="Stop date" value={form.stopDate} onChange={(stopDate) => update({ stopDate })} error={errors['/stop/date']} />
        <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>You're billed for gas used through the stop date.</Typography>
      </Section>
      <Section title="Where should we send your final bill?">
        <RadioGroup value={form.finalBillDelivery} onChange={(e) => update({ finalBillDelivery: e.target.value as WizardForm['finalBillDelivery'] })}>
          <RadioOption value="MAIL" label="Mail it to a forwarding address" hint="Enter the address below" />
          <RadioOption value="EMAIL" label="Email only" hint={`Sent to ${p.email}`} />
        </RadioGroup>
        {form.finalBillDelivery === 'MAIL' && (
          <Box sx={{ mt: 2 }}>
            <AddressFields
              value={form.forwardingAddress} onChange={(forwardingAddress) => update({ forwardingAddress })}
              errors={errors} prefix="/finalBill/address" streetLabel="Forwarding street address"
            />
          </Box>
        )}
      </Section>
      <Section title="Final meter reading">
        <FormControl error={Boolean(errors['/finalReading'])}>
          <RadioGroup value={form.finalReading} onChange={(e) => update({ finalReading: e.target.value as WizardForm['finalReading'] })}>
            <RadioOption value="REMOTE" label="Read it remotely" hint="Your smart meter reports the final reading on its own" />
            <RadioOption value="ON_SITE" label="Someone will be there" hint="A technician may need access to the meter" />
          </RadioGroup>
          {errors['/finalReading'] && <FormHelperText>{errors['/finalReading']}</FormHelperText>}
        </FormControl>
      </Section>
      <NotifyEmail {...p} />
    </>
  );
}

export function MoveDetails(p: DetailsProps) {
  const { form, update, errors } = p;
  return (
    <>
      <Section title="Stop service here">
        <StopAddress {...p} label="Current address" />
        <DateField label="Stop date" value={form.stopDate} onChange={(stopDate) => update({ stopDate })} error={errors['/stop/date']} />
      </Section>
      <Section title="Start service at your new address">
        <StartAddress {...p} />
        <DateField label="Start date" value={form.startDate} onChange={(startDate) => update({ startDate })} error={errors['/start/date']} />
      </Section>
      <NotifyEmail {...p} />
    </>
  );
}
