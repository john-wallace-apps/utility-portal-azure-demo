// The Idempotency-Key for one wizard (NIS-4: one key per reviewed request body; NIS-10 counsel: pinned
// after an unknown outcome).
//
//   - The same body again (a double click, RETRY after a timeout or 5xx) reuses the key, so the
//     server returns the original request instead of creating a second.
//   - A different body gets a new key, UNLESS an earlier attempt's outcome is unknown (network error,
//     timeout, 5xx). Then the server may already hold a request under this key, so the key is
//     pinned: an edited body under it is either created (nothing was stored) or refused with 409
//     (the first body was stored). Either way, never two requests.
//   - A 202 or a 409 ends the wizard; the page drops this object with it. A 409 under a PINNED key
//     proves the earlier body was stored: the page must say so, never invite a new request.
//
// Lives in a useRef on the wizard page, never at module level: it must not outlive the wizard or
// the signed-in user.

export type Outcome = 'created' | 'conflict' | 'refused' | 'unknown';

/** What a submit's HTTP status (or a network failure, `null`) proves about the server's state. */
export function outcomeOf(status: number | null): Outcome {
  if (status === 202) return 'created';
  if (status === 409) return 'conflict';
  // These are answered before anything is stored: nothing was created.
  if (status === 400 || status === 401 || status === 403 || status === 422 || status === 429) return 'refused';
  return 'unknown';
}

export class SubmitKey {
  private key: string | null = null;
  private body: string | null = null;
  private isPinned = false;

  // No Math.random fallback: without crypto.randomUUID (an insecure context) submit fails loudly.
  constructor(private readonly mint: () => string = () => crypto.randomUUID()) {}

  /** The key to send with `body` (the JSON string of the reviewed body). */
  keyFor(body: string): string {
    if (this.key === null || (!this.isPinned && body !== this.body)) this.key = this.mint();
    this.body = body;
    return this.key;
  }

  /** Records what the attempt proved. Once pinned, the key stays pinned for this wizard. */
  settle(outcome: Outcome): void {
    if (outcome === 'unknown') this.isPinned = true;
  }

  /** True once an attempt's outcome was unknown: the server may hold a request under this key. */
  get pinned(): boolean {
    return this.isPinned;
  }
}
