import { setupWorker } from 'msw/browser';
import { handlers } from '../api/generated/mocks';

// The dev-only API mock (the generated handlers), until the Account Service lands. main.tsx starts
// it only when import.meta.env.DEV and VITE_API_MOCKS=true; a production build never includes it.
export const worker = setupWorker(...handlers);
