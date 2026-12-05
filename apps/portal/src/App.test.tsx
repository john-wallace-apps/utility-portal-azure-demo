import { ThemeProvider } from '@mui/material';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from './App';
import { theme } from './theme';

describe('App', () => {
  it('shows the brand and the placeholder page', () => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ThemeProvider theme={theme}>
          <MemoryRouter initialEntries={['/anything']}>
            <App />
          </MemoryRouter>
        </ThemeProvider>
      </QueryClientProvider>,
    );
    expect(screen.getByText('Demo Utility Co.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /portal is on its way/i })).toBeInTheDocument();
  });
});
