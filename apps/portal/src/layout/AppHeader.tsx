import { AppBar, Box, Button, Toolbar, Typography } from '@mui/material';
import type { ReactNode } from 'react';
import { NavLink } from 'react-router-dom';

export interface NavItem {
  label: string;
  /** A route path; or omitted with onClick for an out-of-scope item (the snackbar). */
  to?: string;
  onClick?: () => void;
}

// The invented brand mark: a plain bolt, nothing that echoes a real utility.
export function BrandMark({ size = 28 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M13 2 4 14h7l-1 8 9-12h-7z" />
    </svg>
  );
}

// One app bar for both sections; the ops section's subtitle ("· Operations") is how the audience
// tells the two windows apart in the demo.
export function AppHeader({ subtitle, nav, right }: { subtitle?: string; nav: NavItem[]; right: ReactNode }) {
  return (
    <AppBar position="static" elevation={2}>
      <Toolbar sx={{ gap: 2, flexWrap: 'wrap', py: { xs: 1, sm: 0 } }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, mr: 2 }}>
          <BrandMark />
          <Typography component="span" sx={{ fontSize: 18, fontWeight: 500, whiteSpace: 'nowrap' }}>
            Demo Utility Co.{subtitle ? ` · ${subtitle}` : ''}
          </Typography>
        </Box>
        <Box component="nav" aria-label="Main" sx={{ display: 'flex', gap: 0.5, flexWrap: 'wrap', flexGrow: 1 }}>
          {nav.map((item) =>
            item.to ? (
              <Button key={item.label} component={NavLink} to={item.to} color="inherit"
                sx={{ opacity: 0.85, '&.active': { opacity: 1, borderBottom: '2px solid #fff', borderRadius: 0 } }}>
                {item.label}
              </Button>
            ) : (
              <Button key={item.label} color="inherit" onClick={item.onClick} sx={{ opacity: 0.85 }}>
                {item.label}
              </Button>
            ),
          )}
        </Box>
        {right}
      </Toolbar>
    </AppBar>
  );
}
