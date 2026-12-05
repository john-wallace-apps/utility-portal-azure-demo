import { Box } from '@mui/material';
import { Outlet } from 'react-router-dom';
import { hasCustomerAccount, type Session } from '../auth/session';
import { useNotInDemo } from '../feedback/NotInDemo';
import { AccountMenu } from './AccountMenu';
import { AppHeader } from './AppHeader';

export function OpsLayout({ session }: { session: Session }) {
  const notInDemo = useNotInDemo();
  return (
    <Box>
      <AppHeader
        subtitle="Operations"
        nav={[
          { label: 'Payment files', to: '/ops/payment-files' },
          { label: 'Dead-letter queue', onClick: notInDemo },
          { label: 'Service requests', to: '/ops/work-queue' },
        ]}
        right={<AccountMenu session={session}
          switchTo={hasCustomerAccount(session) ? { label: 'My account', to: '/overview' } : undefined} />}
      />
      <Box component="main"><Outlet /></Box>
    </Box>
  );
}
