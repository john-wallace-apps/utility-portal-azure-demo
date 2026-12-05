import { Box } from '@mui/material';
import { Outlet } from 'react-router-dom';
import { isOpsAdmin, type Session } from '../auth/session';
import { AccountMenu } from './AccountMenu';
import { AppHeader } from './AppHeader';

export function CustomerLayout({ session }: { session: Session }) {
  return (
    <Box>
      <AppHeader
        nav={[
          { label: 'Overview', to: '/overview' },
          { label: 'Service requests', to: '/requests/new' },
          { label: 'Billing', to: '/billing' },
        ]}
        right={<AccountMenu session={session}
          switchTo={isOpsAdmin(session) ? { label: 'Operations console', to: '/ops/payment-files' } : undefined} />}
      />
      <Box component="main"><Outlet /></Box>
    </Box>
  );
}
