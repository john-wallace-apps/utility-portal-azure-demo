import { Box, Button, Card, Container, Skeleton, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography } from '@mui/material';
import type { ReactNode } from 'react';
import { useAccountSummary, usePayments, useStatements, type AccountSummary, type Payment, type Statement } from '../../account/queries';
import { useSessionState } from '../../auth/session';
import { useNotInDemo } from '../../feedback/NotInDemo';
import {
  amountDueText, fileLabel, formatDay, formatMoney, formatMonth, formatPeriod, nothingOwed, PAYMENT_METHOD_LABELS, paymentMethodPhrase,
} from '../../format/display';
import { Panel, QueryPanel, StatCard, StatGrid, StatNote, StatusChip, StatValue } from '../shared/panels';

// Billing (NIS-9), from the design's Billing artboard. CURRENT BILL and LAST PAYMENT come from
// GET /account/summary, as NIS-4 recorded (one source per fact: after a payment posts, Overview and
// Billing show the same balance); the newest statement adds only its "<Month> statement" label.
// Statements and payments are their own reads, each with its own loading, error and empty state.

const textButtonSx = { p: 0, minWidth: 0, fontSize: 14, fontWeight: 500, letterSpacing: '0.4px' } as const;

export function BillingPage() {
  const state = useSessionState();
  const session = state.status === 'ready' ? state.session : null; // the route guard guarantees ready
  const summary = useAccountSummary();
  const statements = useStatements();
  const payments = usePayments();

  return (
    <Container maxWidth="lg" sx={{ py: 4, display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" component="h1" sx={{ fontSize: 30, fontWeight: 500 }}>Billing</Typography>
        <Typography sx={{ fontSize: 15, color: 'text.secondary', mt: 0.75 }}>Account {session?.accountId}</Typography>
      </Box>
      <QueryPanel query={summary} what="billing summary"
        loading={<StatGrid>{[0, 1, 2].map((i) => <Card key={i} sx={{ p: 3 }}><Skeleton height={120} /></Card>)}</StatGrid>}>
        {(data) => <BillingCards summary={data} newestStatement={statements.data?.[0] ?? null} />}
      </QueryPanel>
      <Panel title="Statements">
        <QueryPanel query={statements} what="statements" isEmpty={(rows) => rows.length === 0} empty="No statements yet.">
          {(rows) => <StatementsTable rows={rows} />}
        </QueryPanel>
      </Panel>
      <Panel title="Payments" aside="Bank payments appear the morning after our nightly file is processed">
        <QueryPanel query={payments} what="payments" isEmpty={(rows) => rows.length === 0} empty="No payments yet.">
          {(rows) => <PaymentsTable rows={rows} />}
        </QueryPanel>
      </Panel>
    </Container>
  );
}

function BillingCards({ summary, newestStatement }: { summary: AccountSummary; newestStatement: Statement | null }) {
  const notInDemo = useNotInDemo();
  const { amountDue, dueDate, lastPayment } = summary;
  const paidUp = nothingOwed(amountDue);
  const due = dueDate && !paidUp ? `due ${formatDay(dueDate, 'long')}` : null;
  const label = newestStatement ? `${formatMonth(newestStatement.statementMonth)} statement` : null;
  const note = paidUp ? 'Nothing due' : [label, due].filter(Boolean).join(' · ');
  return (
    <StatGrid>
      <StatCard label="Current bill">
        <StatValue>{amountDueText(amountDue)}</StatValue>
        {note && <StatNote>{note.charAt(0).toUpperCase() + note.slice(1)}</StatNote>}
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1.5, mt: 0.75 }}>
          <Button variant="contained" onClick={notInDemo}>Pay now</Button>
          <Button variant="outlined" onClick={notInDemo}>View bill</Button>
        </Box>
      </StatCard>
      <StatCard label="Last payment">
        {lastPayment ? (
          <>
            <StatValue>{formatMoney(lastPayment.amount)}</StatValue>
            <StatNote>Posted {formatDay(lastPayment.postedOn, 'long')} · {paymentMethodPhrase(lastPayment.method)}</StatNote>
          </>
        ) : (
          <StatNote>No payments yet</StatNote>
        )}
      </StatCard>
      <StatCard label="Autopay">
        {/* No contract field: always Off in this demo, as the design shows. */}
        <StatusChip label="Off" tone="neutral" size={14} />
        <StatNote>Pay your bill automatically on the due date.</StatNote>
        <Button variant="text" onClick={notInDemo} sx={{ ...textButtonSx, mt: 0.75 }}>Set up autopay</Button>
      </StatCard>
    </StatGrid>
  );
}

function DataTable({ label, head, children }: { label: string; head: string[]; children: ReactNode }) {
  return (
    <TableContainer>
      <Table size="medium" aria-label={label} sx={{ '& th': { fontSize: 12, fontWeight: 500, letterSpacing: '0.6px', color: 'text.secondary', textTransform: 'uppercase' }, '& td, & th': { whiteSpace: 'nowrap' } }}>
        <TableHead><TableRow>{head.map((h, i) => <TableCell key={i}>{h}</TableCell>)}</TableRow></TableHead>
        <TableBody>{children}</TableBody>
      </Table>
    </TableContainer>
  );
}

function StatementsTable({ rows }: { rows: Statement[] }) {
  const notInDemo = useNotInDemo();
  return (
    <DataTable label="Statements" head={['Statement', 'Service period', 'Amount', 'Due', '']}>
      {rows.map((s) => {
        const month = formatMonth(s.statementMonth, true);
        return (
          <TableRow key={s.id}>
            <TableCell>{month}</TableCell>
            <TableCell>{formatPeriod(s.periodStart, s.periodEnd)}</TableCell>
            <TableCell>{formatMoney(s.amount)}</TableCell>
            <TableCell>{formatDay(s.dueDate)}</TableCell>
            <TableCell><Button variant="text" onClick={notInDemo} aria-label={`View PDF, ${month} statement`} sx={textButtonSx}>View PDF</Button></TableCell>
          </TableRow>
        );
      })}
    </DataTable>
  );
}

function PaymentsTable({ rows }: { rows: Payment[] }) {
  return (
    <DataTable label="Payments" head={['Date', 'Amount', 'Method', 'Received via', 'Status']}>
      {rows.map((p) => (
        <TableRow key={p.id}>
          <TableCell>{formatDay(p.postedOn, 'shortYear')}</TableCell>
          <TableCell>{formatMoney(p.amount)}</TableCell>
          <TableCell>{PAYMENT_METHOD_LABELS[p.method]}</TableCell>
          <TableCell><Box component="span" sx={{ fontFamily: "'Roboto Mono', monospace", fontSize: 13 }}>{fileLabel(p.fileName)}</Box></TableCell>
          <TableCell><StatusChip label="Posted" tone="success" /></TableCell>
        </TableRow>
      ))}
    </DataTable>
  );
}
