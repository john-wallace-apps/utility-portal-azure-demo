import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, TextField, Typography } from '@mui/material';
import { useState } from 'react';
import { REJECT_REASON_TEXT } from '../../api/generated/rejectReasons';
import { detailLines, REJECT_REASON_LABELS, REQUEST_TYPE_TITLES } from '../../format/display';
import type { RejectReasonCode, WorkItem } from '../../ops/queries';

// Reject one request (NIS-12). The clerk picks a reason code; there is no text field. What the customer
// will see is shown read-only, and it is the contract's canned text for that code (John, NIS-5).

const CODES = Object.keys(REJECT_REASON_LABELS) as RejectReasonCode[];

export function RejectDialog({ item, pending, errorText, onClose, onReject }: {
  item: WorkItem;
  pending: boolean;
  errorText?: string;
  onClose: () => void;
  onReject: (reasonCode: RejectReasonCode) => void;
}) {
  const [code, setCode] = useState<RejectReasonCode | ''>('');
  return (
    // While the reject is in flight the dialog stays: Cancel, Escape and the backdrop wait for it (NIS-49 O1).
    <Dialog open onClose={() => { if (!pending) onClose(); }} aria-labelledby="reject-title" fullWidth maxWidth="sm">
      <DialogTitle id="reject-title">Reject {REQUEST_TYPE_TITLES[item.type].toLowerCase()} request</DialogTitle>
      <DialogContent sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
        <Box>
          <Typography sx={{ fontSize: 14 }}>{item.requestId} · Account {item.accountId}</Typography>
          {detailLines(item.details).map((line) => <Typography key={line} sx={{ fontSize: 14, color: 'text.secondary' }}>{line}</Typography>)}
        </Box>
        <TextField select required label="Reason" value={code} sx={{ mt: 1 }}
          onChange={(e) => setCode(e.target.value as RejectReasonCode)}>
          {CODES.map((c) => <MenuItem key={c} value={c}>{REJECT_REASON_LABELS[c]}</MenuItem>)}
        </TextField>
        {code && (
          <Box aria-label="The customer will see">
            <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>The customer will see:</Typography>
            <Typography sx={{ fontSize: 15 }}>{REJECT_REASON_TEXT[code]}</Typography>
          </Box>
        )}
        {errorText && <Alert severity="warning">{errorText}</Alert>}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose} disabled={pending}>Cancel</Button>
        <Button variant="contained" color="error" disabled={!code || pending} onClick={() => code && onReject(code)}>Reject request</Button>
      </DialogActions>
    </Dialog>
  );
}
