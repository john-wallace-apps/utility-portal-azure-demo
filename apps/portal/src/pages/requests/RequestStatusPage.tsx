import { Alert, Box, Button, Card, Container, Link, Skeleton, Typography } from '@mui/material';
import { Link as RouterLink, useParams } from 'react-router-dom';
import type { components } from '../../api/generated/schema';
import { useSessionState } from '../../auth/session';
import { useNotInDemo } from '../../feedback/NotInDemo';
import { formatDay, formatInstantLong, isOpen, REQUEST_TYPE_TITLES, requestChip } from '../../format/display';
import { useServiceRequest } from '../../requests/queries';
import { timelineRows, type RowState, type ServiceRequest, type TimelineRow } from '../../requests/timeline';
import { QueryPanel, StatusChip } from '../shared/panels';

// The request status page (NIS-11), from the design's Status artboard: GET /service-requests/{id},
// polled every 3 s until the request is confirmed or rejected (requests/queries.ts). Loading, not
// found and failed states are QueryPanel's; the back link sits outside it, so every state has a way out.

type Address = components['schemas']['Address'];

export function RequestStatusPage() {
  const { id = '' } = useParams();
  const request = useServiceRequest(id);
  return (
    <Container maxWidth="lg" sx={{ py: 4, display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Link component={RouterLink} to="/overview" sx={{ fontSize: 14, textDecoration: 'none' }}>← Back to overview</Link>
      <QueryPanel query={request} what="request status" loading={<Skeleton variant="rounded" height={320} />}
        notFound="We couldn't find that request. Check the link, or find your requests on your overview.">
        {(sr) => <RequestStatus sr={sr} />}
      </QueryPanel>
    </Container>
  );
}

function RequestStatus({ sr }: { sr: ServiceRequest }) {
  const chip = requestChip(sr.status);
  const emailed = sr.details.notifyEmail !== false;
  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.75 }}>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '12px 16px' }}>
          <Typography variant="h4" component="h1" sx={{ fontSize: 30, fontWeight: 500 }}>{REQUEST_TYPE_TITLES[sr.type]} · {sr.id}</Typography>
          <StatusChip label={chip.label} tone={chip.tone} size={14} />
        </Box>
        <Typography sx={{ fontSize: 15, color: 'text.secondary' }}>
          Submitted {formatInstantLong(sr.submittedAt)}.{isOpen(sr.status) && emailed && " We'll email you when it's confirmed."}
        </Typography>
      </Box>
      {sr.rejection && (
        // The customer-facing text exactly as received: the standard text for its reason code (NIS-5).
        <Alert severity="error"><strong>Your request wasn't accepted.</strong> {sr.rejection.reasonText}</Alert>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 3, alignItems: 'flex-start' }}>
        <Card component="section" aria-label="Progress" sx={{ flex: '999 1 560px', minWidth: 0, p: 3.5 }}>
          <Typography variant="h6" component="h2" sx={{ fontSize: 18, fontWeight: 500, mb: 2.5 }}>Progress</Typography>
          <Box component="ol" sx={{ listStyle: 'none', m: 0, p: 0 }}>
            {timelineRows(sr).map((row, i, all) => <Step key={row.key} row={row} last={i === all.length - 1} />)}
          </Box>
        </Card>
        <Box sx={{ flex: '1 1 300px', display: 'flex', flexDirection: 'column', gap: 3 }}>
          <Details sr={sr} />
          <Box component="section" aria-label="For support"
            sx={{ bgcolor: '#fff', borderRadius: 2, border: '1px dashed #90A4C0', px: 3, py: 2.5, display: 'flex', flexDirection: 'column', gap: 1 }}>
            <Typography component="h2" sx={{ fontSize: 13, fontWeight: 500, letterSpacing: '0.6px', color: 'text.secondary' }}>FOR SUPPORT</Typography>
            <Typography sx={{ fontSize: 14, lineHeight: 1.5 }}>Quote this reference if you call us:</Typography>
            {/* The full trace id: Jaeger and Application Insights both look a trace up by it (plan). */}
            <Box component="code" sx={{ fontFamily: "'Roboto Mono', monospace", fontSize: 13, px: 1.25, py: 1, bgcolor: '#F5F7FA', borderRadius: 1, overflowWrap: 'anywhere' }}>
              {sr.correlationId}
            </Box>
          </Box>
        </Box>
      </Box>
    </Box>
  );
}

const MARKS: Record<RowState, { ring: string; fill: string; line: string }> = {
  done: { ring: '#2E7D32', fill: '#2E7D32', line: '#2E7D32' },
  current: { ring: '#1565C0', fill: '#E3F2FD', line: '#BFC8D4' },
  pending: { ring: '#9AA6B4', fill: '#ffffff', line: '#BFC8D4' },
  rejected: { ring: '#C62828', fill: '#C62828', line: '#BFC8D4' },
};

function Step({ row, last }: { row: TimelineRow; last: boolean }) {
  const mark = MARKS[row.state];
  return (
    <Box component="li" aria-current={row.state === 'current' ? 'step' : undefined} sx={{ display: 'flex', gap: 2 }}>
      <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
        <Box component="span" sx={{
          width: 28, height: 28, borderRadius: '50%', bgcolor: mark.fill, flexShrink: 0, display: 'flex', alignItems: 'center', justifyContent: 'center',
          border: row.state === 'current' ? `3px solid ${mark.ring}` : row.state === 'pending' ? `2px solid ${mark.ring}` : 'none',
        }}>
          {row.state === 'done' && <Icon d="M5 12l5 5L19 7" />}
          {row.state === 'rejected' && <Icon d="M6 6l12 12M18 6L6 18" />}
        </Box>
        {!last && <Box component="span" sx={{ flex: 1, width: 2, minHeight: 28, bgcolor: mark.line }} />}
      </Box>
      <Box sx={{ pb: last ? 0 : 2.5, display: 'flex', flexDirection: 'column', gap: 0.25 }}>
        <Typography sx={{
          fontSize: 16,
          fontWeight: row.state === 'current' ? 700 : 500,
          color: row.state === 'current' ? '#0D47A1' : row.state === 'pending' ? 'text.secondary' : row.state === 'rejected' ? '#8E1B1B' : 'text.primary',
        }}>
          {row.label}
        </Typography>
        {row.note && <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>{row.note}</Typography>}
      </Box>
    </Box>
  );
}

function Icon({ d }: { d: string }) {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#ffffff" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={d} />
    </svg>
  );
}

const place = (a: Address, day: string) => `${a.line1}, ${a.city} · ${formatDay(day)}`;

function Details({ sr }: { sr: ServiceRequest }) {
  const notInDemo = useNotInDemo();
  const state = useSessionState();
  const email = state.status === 'ready' ? state.session.email : null; // the route guard guarantees ready
  const d = sr.details;
  const lines: [string, string][] = [];
  if (d.type === 'STOP' || d.type === 'MOVE') lines.push(['Stop service', place(d.stop.address, d.stop.date)]);
  if (d.type === 'START' || d.type === 'MOVE') lines.push(['Start service', place(d.start.address, d.start.date)]);
  if (d.type === 'STOP') {
    const bill = d.finalBill;
    lines.push(['Final bill', bill.delivery === 'MAIL' && bill.address ? `By mail to ${bill.address.line1}, ${bill.address.city}` : 'By email']);
  }
  if (d.notifyEmail !== false && email) lines.push(['Updates to', email]);
  return (
    <Card component="section" aria-label="Request details" sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 1.75 }}>
      <Typography variant="h6" component="h2" sx={{ fontSize: 16, fontWeight: 500 }}>Request details</Typography>
      {lines.map(([label, value]) => (
        <Box key={label} sx={{ display: 'flex', flexDirection: 'column', gap: 0.25 }}>
          <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>{label}</Typography>
          <Typography sx={{ fontSize: 15 }}>{value}</Typography>
        </Box>
      ))}
      {isOpen(sr.status) && (
        <Button onClick={notInDemo} sx={{ alignSelf: 'flex-start', p: 0, minWidth: 0, fontSize: 14, fontWeight: 500, letterSpacing: '0.4px' }}>Change or cancel</Button>
      )}
    </Card>
  );
}
