import { Alert, Box, Button, Container, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography } from '@mui/material';
import { useState } from 'react';
import { ApiError } from '../../api/client';
import { detailLines, formatInstant, REQUEST_TYPE_TITLES } from '../../format/display';
import { useDecision, useOpsSettings, useWorkQueue, type RejectReasonCode, type WorkItem } from '../../ops/queries';
import { Panel, QueryPanel } from '../shared/panels';
import { AutoConfirmPanel } from './AutoConfirmPanel';
import { RejectDialog } from './RejectDialog';

// The Mock CIS work queue (NIS-12): a new ops screen in the design's ops look. Every message here is
// fixed copy: an error's message or problem detail is never shown (it can carry server text).

export const WORK_QUEUE_HEADING = 'Service request work queue';

type Notice = { severity: 'info' | 'warning'; text: string } | null;

export function WorkQueuePage() {
  const queue = useWorkQueue();
  const settings = useOpsSettings();
  const decision = useDecision();
  const [rejecting, setRejecting] = useState<WorkItem | null>(null);
  const [notice, setNotice] = useState<Notice>(null);

  const decide = (item: WorkItem, choice: { action: 'confirm' } | { action: 'reject'; reasonCode: RejectReasonCode }) => {
    setNotice(null);
    decision.mutate({ requestId: item.requestId, ...choice }, {
      onSuccess: () => setRejecting(null),
      onError: (error) => {
        const decided = error instanceof ApiError && (error.status === 409 || error.status === 404);
        if (decided) setRejecting(null);
        setNotice(decided
          ? { severity: 'info', text: 'That request was already decided, so it has left the queue.' }
          : { severity: 'warning', text: "We couldn't save that decision. Please try again." });
      },
    });
  };

  const auto = settings.data?.autoConfirm ? settings.data : null;
  return (
    <Container maxWidth="lg" sx={{ py: 4, display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" component="h1" sx={{ fontSize: 30, fontWeight: 500 }}>{WORK_QUEUE_HEADING}</Typography>
        <Typography sx={{ fontSize: 15, color: 'text.secondary', mt: 0.75 }}>Requests waiting on the billing system</Typography>
      </Box>
      <AutoConfirmPanel query={settings} />
      <Panel title="Pending requests" aside="Refreshes every 3 seconds">
        {auto && (
          <Alert severity="info" sx={{ mb: 2 }}>
            Auto-confirm is on: requests confirm {auto.autoConfirmDelaySeconds} s after they arrive.
          </Alert>
        )}
        {notice && !rejecting && <Alert severity={notice.severity} sx={{ mb: 2 }} onClose={() => setNotice(null)}>{notice.text}</Alert>}
        <QueryPanel query={queue} what="work queue" isEmpty={(items) => items.length === 0} empty="No requests waiting.">
          {(items) => (
            <TableContainer>
              <Table aria-label="Pending requests">
                <TableHead>
                  <TableRow>
                    <TableCell>Request</TableCell>
                    <TableCell>Account</TableCell>
                    <TableCell>Submitted</TableCell>
                    <TableCell>Details</TableCell>
                    <TableCell align="right">Decision</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {items.map((item) => (
                    <TableRow key={item.requestId}>
                      <TableCell>
                        <Typography sx={{ fontSize: 14, fontWeight: 500 }}>{REQUEST_TYPE_TITLES[item.type]}</Typography>
                        <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>{item.requestId}</Typography>
                      </TableCell>
                      <TableCell>{item.accountId}</TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatInstant(item.submittedAt)}</TableCell>
                      <TableCell>{detailLines(item.details).map((line) => <Typography key={line} sx={{ fontSize: 14 }}>{line}</Typography>)}</TableCell>
                      <TableCell align="right">
                        <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
                          <Button variant="contained" size="small" disabled={decision.isPending}
                            aria-label={`Confirm ${item.requestId}`} onClick={() => decide(item, { action: 'confirm' })}>Confirm</Button>
                          <Button variant="outlined" color="error" size="small" disabled={decision.isPending}
                            aria-label={`Reject ${item.requestId}`} onClick={() => { setNotice(null); setRejecting(item); }}>Reject</Button>
                        </Stack>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </QueryPanel>
      </Panel>
      {rejecting && (
        <RejectDialog item={rejecting} pending={decision.isPending} errorText={notice?.text}
          onClose={() => { setRejecting(null); setNotice(null); }}
          onReject={(reasonCode) => decide(rejecting, { action: 'reject', reasonCode })} />
      )}
    </Container>
  );
}
