import { Box, Button, Checkbox, Divider, FormControlLabel, Typography } from '@mui/material';
import type { ReactNode } from 'react';
import { formatAddress, formatDate, toBody, type WizardForm } from '../../requests/model';
import { REQUEST_TYPE_TITLES } from '../../format/display';
import { useActiveServiceAddresses } from './DetailsStep';

function Block({ title, onEdit, rows }: { title: string; onEdit: () => void; rows: [string, ReactNode][] }) {
  return (
    <Box component="section" sx={{ py: 2 }}>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 500 }}>{title}</Typography>
        <Button size="small" onClick={onEdit} aria-label={`Edit ${title.toLowerCase()}`}>Edit</Button>
      </Box>
      {rows.map(([label, value]) => (
        <Box key={label} sx={{ display: 'flex', gap: 2, py: 0.5 }}>
          <Typography color="text.secondary" sx={{ width: 140, flexShrink: 0 }}>{label}</Typography>
          <Typography>{value}</Typography>
        </Box>
      ))}
    </Box>
  );
}

/** The one review for whichever type was chosen, rendered from the body that will be sent. */
export function ReviewStep({ form, email, accountId, authorized, onAuthorized, onEdit }: {
  form: WizardForm;
  email: string;
  accountId: string;
  authorized: boolean;
  onAuthorized: (v: boolean) => void;
  onEdit: (step: 0 | 1) => void;
}) {
  const addresses = useActiveServiceAddresses();
  const body = toBody(form);
  const stopAddress = (id: string) => {
    const found = addresses.data?.find((a) => a.id === id);
    return found ? formatAddress(found.address) : id;
  };
  const details = () => onEdit(1);
  const blocks: ReactNode[] = [
    <Block key="request" title="Request" onEdit={() => onEdit(0)} rows={[['Type', REQUEST_TYPE_TITLES[body.type]], ['Account', accountId]]} />,
  ];
  if (body.type === 'STOP' || body.type === 'MOVE') {
    blocks.push(<Block key="stop" title="Stop service" onEdit={details}
      rows={[['Address', stopAddress(body.stop.serviceAddressId)], ['Stop date', formatDate(body.stop.date)]]} />);
  }
  if (body.type === 'START' || body.type === 'MOVE') {
    blocks.push(<Block key="start" title="Start service" onEdit={details}
      rows={[['Address', formatAddress(body.start.address)], ['Start date', formatDate(body.start.date)]]} />);
  }
  if (body.type === 'START') {
    const rows: [string, ReactNode][] = [['Contact phone', body.meterAccess.phone]];
    if (body.meterAccess.notes) rows.push(['Access notes', body.meterAccess.notes]);
    blocks.push(<Block key="meter" title="Meter access" onEdit={details} rows={rows} />);
  }
  if (body.type === 'STOP') {
    blocks.push(<Block key="final" title="Final bill" onEdit={details} rows={[
      ['Send to', body.finalBill.delivery === 'MAIL' && body.finalBill.address ? formatAddress(body.finalBill.address) : `Email only (${email})`],
      ['Final reading', body.finalReading === 'REMOTE' ? 'Read remotely' : 'Someone will be there'],
    ]} />);
  }
  blocks.push(<Block key="updates" title="Updates" onEdit={details} rows={[['Email', body.notifyEmail ? email : 'No email updates']]} />);

  return (
    <>
      {blocks.flatMap((b, i) => (i === 0 ? [b] : [<Divider key={`d${i}`} />, b]))}
      <Divider sx={{ mb: 2 }} />
      <FormControlLabel
        control={<Checkbox checked={authorized} onChange={(e) => onAuthorized(e.target.checked)} />}
        label="I'm authorized to make changes to this account"
      />
    </>
  );
}
