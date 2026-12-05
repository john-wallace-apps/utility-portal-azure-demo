import { createTheme } from '@mui/material/styles';

// "Demo Utility Co." is an invented brand. The design uses MUI's default Material look with
// primary #1565C0 on a #F5F7FA page, in Roboto (self-hosted via @fontsource, imported in main.tsx).
export const theme = createTheme({
  palette: {
    primary: { main: '#1565C0', dark: '#0D47A1' },
    background: { default: '#F5F7FA' },
    text: { primary: '#1f2937', secondary: '#5F6B7A' },
  },
  typography: { fontFamily: 'Roboto, system-ui, sans-serif' },
});
