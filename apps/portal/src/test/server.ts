import { setupServer } from 'msw/node';
import { handlers } from '../api/generated/mocks';

// Every test runs against the mocks generated from the ratified contract (each operation's
// default example). Tests swap in other examples with server.use(respondWith(op, name)).
export const server = setupServer(...handlers);
