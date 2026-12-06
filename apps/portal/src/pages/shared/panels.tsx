import { Alert, Box, Button, Card, Skeleton, Stack, Typography } from '@mui/material';
import type { UseQueryResult } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { ApiError } from '../../api/client';
import type { ChipTone } from '../../format/display';

// The building blocks Overview and Billing share (NIS-9): a stat card, a status chip, a titled
// panel, and QueryPanel, which is the ONE place a data panel's loading, error and empty states are
// written. The error state shows fixed copy, never the response body or error.message (counsel).

const CHIP_COLOURS: Record<ChipTone, { bg: string; fg: string }> = {
  success: { bg: '#E8F5E9', fg: '#1B5E20' },
  pending: { bg: '#FFF4E5', fg: '#8A4B00' },
  error: { bg: '#FDECEA', fg: '#8E1B1B' },
  neutral: { bg: '#ECEFF1', fg: '#37474F' },
};

export function StatusChip({ label, tone, size = 13 }: { label: string; tone: ChipTone; size?: number }) {
  const { bg, fg } = CHIP_COLOURS[tone];
  return (
    <Box component="span" sx={{ px: 1.5, py: 0.5, borderRadius: 4, bgcolor: bg, color: fg, fontSize: size, fontWeight: 500, whiteSpace: 'nowrap' }}>
      {label}
    </Box>
  );
}

/** `warn` paints the design's amber card (the ops QUARANTINED tile, NIS-13). */
export function StatCard({ label, warn = false, children }: { label: string; warn?: boolean; children: ReactNode }) {
  const amber = CHIP_COLOURS.pending;
  return (
    <Card component="section" aria-label={label}
      sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 1.25, alignItems: 'flex-start', ...(warn && { bgcolor: amber.bg, color: amber.fg }) }}>
      <Typography component="h2" sx={{ fontSize: 13, fontWeight: 500, letterSpacing: '0.6px', color: warn ? amber.fg : 'text.secondary', textTransform: 'uppercase' }}>
        {label}
      </Typography>
      {children}
    </Card>
  );
}

export function StatValue({ children }: { children: ReactNode }) {
  return <Typography sx={{ fontSize: 36, fontWeight: 500, lineHeight: 1.2 }}>{children}</Typography>;
}

export function StatNote({ children, warn = false }: { children: ReactNode; warn?: boolean }) {
  return <Typography sx={{ fontSize: 14, color: warn ? CHIP_COLOURS.pending.fg : 'text.secondary' }}>{children}</Typography>;
}

/** The row of three stat cards. */
export function StatGrid({ children }: { children: ReactNode }) {
  return <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: 2.5 }}>{children}</Box>;
}

export function Panel({ title, aside, children }: { title: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <Card component="section" aria-label={title} sx={{ p: 3, pb: 1 }}>
      <Box sx={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'baseline', gap: 1, pb: 1.5 }}>
        <Typography variant="h6" component="h2" sx={{ fontSize: 18, fontWeight: 500 }}>{title}</Typography>
        {aside && <Typography sx={{ fontSize: 13, color: 'text.secondary' }}>{aside}</Typography>}
      </Box>
      {children}
    </Card>
  );
}

/**
 * Loading, error (with Try again) or empty, else the children with the data (under a notice if a
 * refresh failed). `what` reads "your <what>". `notFound`, when given, is the fixed sentence for a 404
 * with nothing shown: an answer, not a failure, so no Try again (NIS-11).
 */
export function QueryPanel<T>({ query, what, notFound, isEmpty, empty, loading, children }: {
  query: UseQueryResult<T>;
  what: string;
  notFound?: string;
  isEmpty?: (data: T) => boolean;
  empty?: string;
  loading?: ReactNode;
  children: (data: T) => ReactNode;
}) {
  if (query.isPending) {
    return (
      <Box role="status" aria-label={`Loading your ${what}`}>
        {loading ?? <Stack spacing={1} sx={{ pb: 2 }}>{[0, 1, 2].map((i) => <Skeleton key={i} height={40} />)}</Stack>}
      </Box>
    );
  }
  const tryAgain = <Button color="inherit" size="small" onClick={() => void query.refetch()} disabled={query.isFetching}>Try again</Button>;
  // TanStack keeps `data` when a refetch fails, so the error state is only for a panel with nothing
  // to show. With data, a failed refresh keeps it on screen under a small notice (NIS-44).
  if (query.isError && query.data === undefined) {
    if (notFound && query.error instanceof ApiError && query.error.status === 404) {
      return <Alert severity="info" sx={{ mb: 2 }}>{notFound}</Alert>;
    }
    return <Alert severity="warning" sx={{ mb: 2 }} action={tryAgain}>We couldn't load your {what}.</Alert>;
  }
  const data = query.data as T;
  const stale = query.isError && <Alert severity="info" sx={{ mb: 2 }} action={tryAgain}>Couldn't refresh your {what}.</Alert>;
  if (isEmpty?.(data)) return <>{stale}<Typography sx={{ py: 2, color: 'text.secondary' }}>{empty}</Typography></>;
  return <>{stale}{children(data)}</>;
}
