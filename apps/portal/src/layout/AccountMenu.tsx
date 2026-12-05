import { Avatar, Box, Divider, IconButton, Menu, MenuItem, Typography } from '@mui/material';
import { useState } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import { useAuth } from '../auth/auth';
import { initials, type Session } from '../auth/session';
import { useNotInDemo } from '../feedback/NotInDemo';

// The avatar menu: name, email, Profile (snackbar), a switch to the other section for a user
// with both roles, and Sign out.
export function AccountMenu({ session, switchTo }: { session: Session; switchTo?: { label: string; to: string } }) {
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const auth = useAuth();
  const notInDemo = useNotInDemo();
  const close = () => setAnchor(null);
  return (
    <>
      <IconButton aria-label="Account menu" aria-haspopup="menu" aria-expanded={anchor ? 'true' : 'false'}
        onClick={(e) => setAnchor(e.currentTarget)} sx={{ p: 0.5 }}>
        <Avatar sx={{ bgcolor: '#E3F2FD', color: 'primary.main', width: 36, height: 36, fontSize: 15, fontWeight: 500 }}>
          {initials(session.name)}
        </Avatar>
      </IconButton>
      <Menu anchorEl={anchor} open={anchor !== null} onClose={close}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }} transformOrigin={{ vertical: 'top', horizontal: 'right' }}>
        <Box sx={{ px: 2, py: 1, maxWidth: 280 }}>
          <Typography sx={{ fontWeight: 500 }} noWrap>{session.name}</Typography>
          <Typography variant="body2" color="text.secondary" noWrap>{session.email}</Typography>
        </Box>
        <Divider />
        {switchTo && (
          <MenuItem component={RouterLink} to={switchTo.to} onClick={close}>{switchTo.label}</MenuItem>
        )}
        <MenuItem onClick={() => { close(); notInDemo(); }}>Profile &amp; settings</MenuItem>
        <MenuItem onClick={() => { close(); void auth.signOut(); }}>Sign out</MenuItem>
      </Menu>
    </>
  );
}
