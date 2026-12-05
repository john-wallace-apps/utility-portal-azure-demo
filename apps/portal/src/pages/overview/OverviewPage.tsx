import { Box, Button, Card, Container, Link, Skeleton, Typography } from '@mui/material';
import { Link as RouterLink } from 'react-router-dom';
import { useAccountActivity, useAccountSummary, type AccountSummary, type ActivityItem } from '../../account/queries';
import { useSessionState } from '../../auth/session';
import { useNotInDemo } from '../../feedback/NotInDemo';
import {
  amountDueText, fileLabel, formatDay, formatInstant, formatInstantDay, formatMoney, formatMonth, greeting, isOpen,
  nothingOwed, openRequestsLine, REQUEST_STATUS_TEXT, REQUEST_TYPE_TITLES, requestChip, type ChipTone,
} from '../../format/display';
import { Panel, QueryPanel, StatCard, StatGrid, StatNote, StatusChip, StatValue } from '../shared/panels';

// Account overview (NIS-9), from the design's Overview artboard: greeting, three cards from
// GET /account/summary, Manage service, and the activity feed from GET /account/activity.

const linkSx = { fontSize: 14, fontWeight: 500, letterSpacing: '0.4px', textDecoration: 'none', mt: 0.75 } as const;

export function OverviewPage() {
  const state = useSessionState();
  const session = state.status === 'ready' ? state.session : null; // the route guard guarantees ready
  const summary = useAccountSummary();
  const address = summary.data?.serviceAddress;

  return (
    <Container maxWidth="lg" sx={{ py: 4, display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" component="h1" sx={{ fontSize: 30, fontWeight: 500 }}>
          {greeting()}{session ? `, ${session.givenName}` : ''}
        </Typography>
        <Typography sx={{ fontSize: 15, color: 'text.secondary', mt: 0.75 }}>
          Account {summary.data?.accountId ?? session?.accountId}
          {address && ` · ${address.line1}, ${address.city}, ${address.state}`}
        </Typography>
      </Box>
      <QueryPanel query={summary} what="account summary" loading={<CardSkeletons />}>
        {(data) => <SummaryCards summary={data} />}
      </QueryPanel>
      <ManageService />
      <Panel title="Account activity" aside="Service requests and payments, newest first">
        <ActivityFeed />
      </Panel>
    </Container>
  );
}

function CardSkeletons() {
  return <StatGrid>{[0, 1, 2].map((i) => <Card key={i} sx={{ p: 3 }}><Skeleton height={120} /></Card>)}</StatGrid>;
}

function SummaryCards({ summary }: { summary: AccountSummary }) {
  const notInDemo = useNotInDemo();
  const { amountDue, dueDate, lastPayment, service, openRequestCount, newestOpenRequest } = summary;
  const paidUp = nothingOwed(amountDue);
  return (
    <StatGrid>
      <StatCard label="Amount due">
        <StatValue>{amountDueText(amountDue)}</StatValue>
        {paidUp ? <StatNote>Nothing due</StatNote> : dueDate && <StatNote>Due {formatDay(dueDate, 'long')}</StatNote>}
        <Button variant="contained" onClick={notInDemo} sx={{ mt: 0.75 }}>Pay now</Button>
      </StatCard>
      <StatCard label="Last payment">
        {lastPayment ? (
          <>
            <StatValue>{formatMoney(lastPayment.amount)}</StatValue>
            <StatNote>Posted {formatDay(lastPayment.postedOn, 'long')} from the nightly bank file</StatNote>
          </>
        ) : (
          <StatNote>No payments yet</StatNote>
        )}
        <Link component={RouterLink} to="/billing" sx={linkSx}>PAYMENT HISTORY</Link>
      </StatCard>
      <StatCard label="Service">
        <StatusChip label={`${service.status === 'ACTIVE' ? 'Active' : 'Inactive'} · Gas`} tone={service.status === 'ACTIVE' ? 'success' : 'neutral'} size={14} />
        <StatNote>{openRequestsLine(openRequestCount, newestOpenRequest?.type ?? null)}</StatNote>
        {newestOpenRequest && <Link component={RouterLink} to={`/requests/${newestOpenRequest.id}`} sx={linkSx}>VIEW STATUS</Link>}
      </StatCard>
    </StatGrid>
  );
}

const MANAGE = [
  { title: 'Start service', note: 'Add service at another address', icon: <path d="M12 8v8M8 12h8" /> },
  { title: 'Stop service', note: 'Final bill to a forwarding address', icon: <path d="M8 12h8" /> },
  { title: 'Move service', note: 'Stop here, start there', icon: <><path d="M3 12h14M13 7l5 5-5 5" /><path d="M21 4v16" /></> },
];

function ManageService() {
  return (
    <Card component="section" aria-label="Manage service" sx={{ p: 3 }}>
      <Typography variant="h6" component="h2" sx={{ fontSize: 18, fontWeight: 500, mb: 2 }}>Manage service</Typography>
      <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 2 }}>
        {MANAGE.map(({ title, note, icon }) => (
          // The wizard opens at its first step; preselecting the type is NOT DOING (plan).
          <Link key={title} component={RouterLink} to="/requests/new" underline="none" color="inherit"
            sx={{ display: 'flex', alignItems: 'center', gap: 1.75, p: 2, border: '1px solid #DDE3EA', borderRadius: 2 }}>
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#1565C0" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              {title !== 'Move service' && <circle cx="12" cy="12" r="9" />}
              {icon}
            </svg>
            <Box component="span" sx={{ display: 'flex', flexDirection: 'column' }}>
              <Typography component="span" sx={{ fontSize: 16, fontWeight: 500 }}>{title}</Typography>
              <Typography component="span" sx={{ fontSize: 13, color: 'text.secondary' }}>{note}</Typography>
            </Box>
          </Link>
        ))}
      </Box>
    </Card>
  );
}

function ActivityFeed() {
  const activity = useAccountActivity();
  return (
    <QueryPanel query={activity} what="account activity" isEmpty={(items) => items.length === 0} empty="No activity yet.">
      {(items) => <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0 }}>{items.map((item) => <ActivityRow key={itemKey(item)} item={item} />)}</Box>}
    </QueryPanel>
  );
}

function itemKey(item: ActivityItem): string {
  if (item.kind === 'REQUEST') return `request-${item.requestId}`;
  if (item.kind === 'PAYMENT') return `payment-${item.paymentId}`;
  return `bill-${item.statementId}`;
}

interface RowView { title: string; detail: string; chip: { label: string; tone: ChipTone }; statusLink: string | null }

function rowView(item: ActivityItem): RowView {
  switch (item.kind) {
    case 'REQUEST': {
      const open = isOpen(item.status);
      return {
        title: `${REQUEST_TYPE_TITLES[item.requestType]} · ${item.requestId}`,
        // An open request shows the time of its newest step; a closed one shows the day.
        detail: `${REQUEST_STATUS_TEXT[item.status]} · ${open ? formatInstant(item.occurredAt) : formatInstantDay(item.occurredAt)}`,
        chip: requestChip(item.status),
        // DETAILS on open requests only, as the design shows (counsel: closed pages are unrehearsed).
        statusLink: open ? `/requests/${item.requestId}` : null,
      };
    }
    case 'PAYMENT':
      return {
        title: `Payment posted · ${formatMoney(item.amount)}`,
        detail: `Bank file ${fileLabel(item.fileName)} · ${formatInstantDay(item.occurredAt)}`,
        chip: { label: 'Posted', tone: 'success' },
        statusLink: null,
      };
    case 'BILL':
      return {
        title: `Bill issued · ${formatMoney(item.amount)}`,
        detail: `${formatMonth(item.statementMonth)} statement · ${formatInstantDay(item.occurredAt)}`,
        chip: { label: 'Issued', tone: 'neutral' },
        statusLink: null,
      };
  }
}

function ActivityRow({ item }: { item: ActivityItem }) {
  const { title, detail, chip, statusLink } = rowView(item);
  return (
    <Box component="li" sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '12px 16px', py: 2, borderTop: '1px solid #EEF1F5' }}>
      <Box sx={{ flex: '1 1 300px', display: 'flex', flexDirection: 'column', gap: 0.25 }}>
        <Typography sx={{ fontSize: 15, fontWeight: 500 }}>{title}</Typography>
        <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>{detail}</Typography>
      </Box>
      <StatusChip label={chip.label} tone={chip.tone} />
      <Box sx={{ width: 58 }}>
        {statusLink && <Link component={RouterLink} to={statusLink} sx={{ fontSize: 14, fontWeight: 500, textDecoration: 'none' }}>DETAILS</Link>}
      </Box>
    </Box>
  );
}
