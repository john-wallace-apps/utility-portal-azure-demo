/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The port comes from the stack's port block (tools/dev/ports.sh): 5183 for the main stack, 518N for
// a lane. strictPort: a taken port is an error, never a silent move onto another lane's port.
const port = Number(process.env.PORTAL_PORT ?? 5183);

export default defineConfig({
  plugins: [react()],
  server: { port, strictPort: true, host: '127.0.0.1', allowedHosts: ['.localhost'] },
  preview: { port, strictPort: true },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
  },
});
