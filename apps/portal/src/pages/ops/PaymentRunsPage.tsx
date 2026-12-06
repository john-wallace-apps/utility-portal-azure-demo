import { Box, Button, Card, Container, Skeleton, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography } from '@mui/material';
import { useNotInDemo } from '../../feedback/NotInDemo';
import {
  countOrDash, formatClock, formatDuration, formatInstant, formatInstantDay, formatMoney, paymentRunChip, quarantineReasonText,
} from '../../format/display';
import {
  useDeadLetterSummary, usePaymentRuns, useQuarantinedRows, type PaymentRun, type QuarantinedRow,
} from '../../ops/queries';
import { Panel, QueryPanel, StatCard, StatGrid, StatNote, StatusChip, StatValue } from '../shared/panels';

// Payment file runs (NIS-13), the design's Admin artboard. Read-only. Every field that came from the
// bank file (file name, account id, raw amount) is rendered as plain text, never parsed or linked:
// whoever drops a file controls them. The reason texts are payment-file.md's (display.ts).

export const PAYMENT_RUNS_HEADING = 'Payment file runs';
const mono = { fontFamily: '"Roboto Mono", monospace', fontSize: 13 } as const;

export function PaymentRunsPage() {
  const runs = usePaymentRuns();
  // The design shows the newest run that has quarantined rows.
  const review = runs.data?.find((r) => (r.rowsQuarantined ?? 0) > 0);

  return (
    <Container maxWidth="lg" sx={{ py: 4, display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" component="h1" sx={{ fontSize: 30, fontWeight: 500 }}>{PAYMENT_RUNS_HEADING}</Typography>
        <Typography sx={{ fontSize: 15, color: 'text.secondary', mt: 0.75 }}>
          Nightly bank files dropped by SFTP, picked up from Blob storage and posted by the payment processor.
        </Typography>
      </Box>
      <QueryPanel query={runs} what="payment file runs" isEmpty={(rows) => rows.length === 0} empty="No payment files yet."
        loading={<StatGrid>{[0, 1, 2, 3].map((i) => <Card key={i} sx={{ p: 3 }}><Skeleton height={90} /></Card>)}</StatGrid>}>
        {(rows) => (
          <Stack spacing={3}>
            <Tiles newest={rows[0]} review={review} />
            <Panel title="Recent files"><RunsTable rows={rows} /></Panel>
            <QuarantinePanel run={review} />
          </Stack>
        )}
      </QueryPanel>
    </Container>
  );
}

function Tiles({ newest, review }: { newest: PaymentRun; review: PaymentRun | undefined }) {
  const running = newest.status === 'RUNNING';
  const rejected = newest.status === 'REJECTED'; // a bad header: nothing ran, so no time or count to show (NIS-49 F2)
  const quarantined = newest.rowsQuarantined;
  const olderBelow = review !== undefined && review.runId !== newest.runId; // the panel below names an older file (F1)
  return (
    <StatGrid>
      <StatCard label="Last run">
        {rejected ? (
          <><StatValue>—</StatValue><StatNote>{paymentRunChip(newest.status).label}</StatNote></>
        ) : running || !newest.finishedAt ? (
          <><StatValue>Running</StatValue><StatNote>Started {formatInstant(newest.startedAt)}</StatNote></>
        ) : (
          <><StatValue>{formatClock(newest.finishedAt)}</StatValue>
            <StatNote>{formatInstantDay(newest.finishedAt)} · took {formatDuration(newest.startedAt, newest.finishedAt)}</StatNote></>
        )}
      </StatCard>
      <StatCard label="Rows posted">
        <StatValue>{running || rejected ? '—' : countOrDash(newest.rowsPosted)}</StatValue>
        {!running && !rejected && <StatNote>{formatMoney(newest.postedAmount)} total</StatNote>}
      </StatCard>
      <StatCard label="Quarantined" warn={(quarantined ?? 0) > 0}>
        <StatValue>{quarantined == null ? '—' : `${quarantined} ${quarantined === 1 ? 'row' : 'rows'}`}</StatValue>
        {(quarantined ?? 0) > 0 ? <StatNote warn>Need review below</StatNote>
          : olderBelow ? <StatNote warn>Older file below</StatNote>
          : quarantined === 0 && <StatNote>Nothing to review</StatNote>}
      </StatCard>
      <DeadLetterTile />
    </StatGrid>
  );
}

function DeadLetterTile() {
  const summary = useDeadLetterSummary();
  return (
    <StatCard label="Dead-lettered emails">
      <QueryPanel query={summary} what="dead-letter count" loading={<Skeleton width={80} height={44} />}>
        {(s) => <><StatValue>{s.emails.count.toLocaleString('en-US')}</StatValue><StatNote>Service Bus · last {s.emails.windowHours} h</StatNote></>}
      </QueryPanel>
    </StatCard>
  );
}

function RunsTable({ rows }: { rows: PaymentRun[] }) {
  return (
    <TableContainer>
      <Table aria-label="Recent files">
        <TableHead>
          <TableRow>
            {['File', 'Received', 'Rows', 'Posted', 'Quarantined', 'Status'].map((h) => <TableCell key={h}>{h}</TableCell>)}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((run) => {
            const chip = paymentRunChip(run.status);
            return (
              <TableRow key={run.runId}>
                <TableCell sx={mono}>{run.fileName}</TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatInstant(run.receivedAt)}</TableCell>
                <TableCell>{countOrDash(run.rowsTotal)}</TableCell>
                <TableCell>{run.status === 'RUNNING' ? '—' : countOrDash(run.rowsPosted)}</TableCell>
                <TableCell>{countOrDash(run.rowsQuarantined)}</TableCell>
                <TableCell><StatusChip label={chip.label} tone={chip.tone} /></TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </TableContainer>
  );
}

function QuarantinePanel({ run }: { run: PaymentRun | undefined }) {
  const quarantine = useQuarantinedRows(run?.runId);
  const notInDemo = useNotInDemo();
  if (!run) return <Panel title="Quarantined rows"><Typography sx={{ py: 2, color: 'text.secondary' }}>No rows need review.</Typography></Panel>;
  return (
    <Panel title={`Quarantined rows · ${run.fileName}`}>
      <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end', pb: 1.5 }}>
        <Button variant="outlined" onClick={notInDemo}>Download</Button>
        <Button variant="contained" disableElevation onClick={notInDemo}>Reprocess selected</Button>
      </Stack>
      <QueryPanel query={quarantine} what="quarantined rows" notFound="That run is no longer available."
        isEmpty={(rows) => rows.length === 0} empty="No rows need review.">
        {(rows) => <QuarantineTable rows={rows} />}
      </QueryPanel>
    </Panel>
  );
}

function QuarantineTable({ rows }: { rows: QuarantinedRow[] }) {
  return (
    <TableContainer>
      <Table aria-label="Quarantined rows">
        <TableHead>
          <TableRow>{['Row', 'Account', 'Amount', 'Reason'].map((h) => <TableCell key={h}>{h}</TableCell>)}</TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={row.rowNumber}>
              <TableCell>{countOrDash(row.rowNumber)}</TableCell>
              <TableCell sx={mono}>{row.accountId ?? '—'}</TableCell>
              <TableCell sx={mono}>{row.amountRaw ?? '—'}</TableCell>
              <TableCell sx={{ whiteSpace: 'normal' }}>
                <Typography sx={{ fontSize: 14 }}>{quarantineReasonText(row.reasonCode)}</Typography>
                {row.detail && <Typography sx={{ fontSize: 13, color: 'text.secondary', overflowWrap: 'anywhere' }}>{row.detail}</Typography>}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
