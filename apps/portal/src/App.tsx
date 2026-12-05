import { AppBar, Box, Toolbar, Typography } from '@mui/material';
import { Route, Routes } from 'react-router-dom';
import { PlaceholderPage } from './pages/PlaceholderPage';

export function App() {
  return (
    <Box>
      <AppBar position="static">
        <Toolbar>
          <Typography variant="h6" component="div">
            Demo Utility Co.
          </Typography>
        </Toolbar>
      </AppBar>
      <Routes>
        <Route path="*" element={<PlaceholderPage />} />
      </Routes>
    </Box>
  );
}
