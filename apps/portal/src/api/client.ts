import type { AuthClient } from '../auth/auth';
import type { components } from './generated/schema';

// The one way the portal calls the gateway. It adds the ACCESS token (never the id token), parses
// RFC 9457 problem details into ApiError, and on a 401 renews once and retries once; a second 401
// sends the user to sign-in. It never adds an account id: the services take it from the token.
// It logs nothing (no bodies, no names).

export type Problem = components['schemas']['Problem'];

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly problem: Problem | null,
  ) {
    super(problem?.detail ?? problem?.title ?? `HTTP ${status}`);
    this.name = 'ApiError';
  }
}

export interface RequestOptions {
  body?: unknown;
  headers?: Record<string, string>;
}

export interface ApiClient {
  request<T>(method: string, path: string, options?: RequestOptions): Promise<T>;
}

export function createApiClient(baseUrl: string, auth: AuthClient, currentPath: () => string): ApiClient {
  const base = baseUrl.replace(/\/+$/, '');

  async function send(method: string, path: string, options: RequestOptions): Promise<Response> {
    const user = await auth.currentUser();
    const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
    if (user) headers.Authorization = `Bearer ${user.accessToken}`;
    if (options.body !== undefined) headers['Content-Type'] = 'application/json';
    return fetch(`${base}/api${path}`, {
      method,
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    });
  }

  return {
    async request<T>(method: string, path: string, options: RequestOptions = {}): Promise<T> {
      let response = await send(method, path, options);
      if (response.status === 401 && (await auth.renew())) {
        response = await send(method, path, options);
      }
      if (response.status === 401) {
        void auth.signIn(currentPath());
        throw new ApiError(401, await readProblem(response));
      }
      if (!response.ok) throw new ApiError(response.status, await readProblem(response));
      if (response.status === 204) return undefined as T;
      return (await response.json()) as T;
    },
  };
}

async function readProblem(response: Response): Promise<Problem | null> {
  try {
    const body = (await response.json()) as Partial<Problem>;
    return typeof body?.status === 'number' && typeof body.title === 'string' ? (body as Problem) : null;
  } catch {
    return null;
  }
}
