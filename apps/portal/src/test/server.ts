import { setupServer } from 'msw/node';

// No handlers yet: the generated mocks from the account API contract arrive with NIS-4/NIS-8.
export const server = setupServer();
