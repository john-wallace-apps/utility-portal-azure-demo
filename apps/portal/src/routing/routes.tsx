import type { ReactElement } from 'react';
import { Route, Routes } from 'react-router-dom';
import { CustomerLayout } from '../layout/CustomerLayout';
import { OpsLayout } from '../layout/OpsLayout';
import { AuthCallbackPage } from '../pages/AuthCallbackPage';
import { BillingPage } from '../pages/billing/BillingPage';
import { PlaceholderPage } from '../pages/PlaceholderPage';
import { OverviewPage } from '../pages/overview/OverviewPage';
import { WorkQueuePage } from '../pages/ops/WorkQueuePage';
import { NewRequestPage } from '../pages/requests/NewRequestPage';
import { RequestStatusPage } from '../pages/requests/RequestStatusPage';
import { SignInPage } from '../pages/SignInPage';
import { NoAccountPage, NotFoundPage } from '../pages/StatusPages';
import { HomeRedirect, RequireAccess, type Access } from './RequireAccess';

// THE route table: every guarded screen sits in exactly one section, and the section's `access` is
// checked once, by the guard on its parent route, so no child can render without it. The guard
// test walks this table, so a route added to a section is covered without touching the test.

export interface ScreenRoute {
  path: string;
  element: ReactElement;
}

export interface Section {
  name: string;
  access: Access;
  layout: typeof CustomerLayout;
  routes: ScreenRoute[];
}

export const sections: Section[] = [
  {
    name: 'customer',
    access: 'customer-account',
    layout: CustomerLayout,
    routes: [
      { path: '/overview', element: <OverviewPage /> },
      { path: '/billing', element: <BillingPage /> },
      { path: '/requests/new', element: <NewRequestPage /> },
      { path: '/requests/:id', element: <RequestStatusPage /> },
    ],
  },
  {
    name: 'ops',
    access: 'ops-admin',
    layout: OpsLayout,
    routes: [
      { path: '/ops/payment-files', element: <PlaceholderPage title="Payment file runs" card="NIS-13" /> },
      { path: '/ops/work-queue', element: <WorkQueuePage /> },
    ],
  },
];

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/sign-in" element={<SignInPage />} />
      <Route path="/auth/callback" element={<AuthCallbackPage />} />
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/no-account" element={<NoAccountPage />} />
      {sections.map(({ name, access, layout: Layout, routes }) => (
        <Route key={name} element={<RequireAccess access={access}>{(session) => <Layout session={session} />}</RequireAccess>}>
          {routes.map((r) => <Route key={r.path} path={r.path} element={r.element} />)}
        </Route>
      ))}
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
