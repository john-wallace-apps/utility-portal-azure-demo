import { describe, expect, it } from 'vitest';
import { outcomeOf, SubmitKey } from './idempotency';

function counter() {
  let n = 0;
  return () => `key-${++n}`;
}

describe('SubmitKey', () => {
  it('reuses the key for the same body (double click, RETRY)', () => {
    const k = new SubmitKey(counter());
    expect(k.keyFor('{"a":1}')).toBe('key-1');
    expect(k.keyFor('{"a":1}')).toBe('key-1');
  });

  it('mints a new key for a different body after a refusal (422: nothing was stored)', () => {
    const k = new SubmitKey(counter());
    k.keyFor('{"a":1}');
    k.settle('refused');
    expect(k.keyFor('{"a":2}')).toBe('key-2');
  });

  it('pins the key after an unknown outcome, even when the body is edited', () => {
    const k = new SubmitKey(counter());
    k.keyFor('{"a":1}');
    k.settle('unknown');
    expect(k.keyFor('{"a":2}')).toBe('key-1');
    // Still pinned after a later refusal: the first body may be stored under this key.
    k.settle('refused');
    expect(k.keyFor('{"a":3}')).toBe('key-1');
  });

  it('uses crypto.randomUUID by default', () => {
    expect(new SubmitKey().keyFor('{}')).toMatch(/^[0-9a-f-]{36}$/);
  });
});

describe('outcomeOf', () => {
  it.each([
    [202, 'created'],
    [409, 'conflict'],
    [400, 'refused'],
    [401, 'refused'],
    [403, 'refused'],
    [422, 'refused'],
    [429, 'refused'],
    [500, 'unknown'],
    [503, 'unknown'],
    [504, 'unknown'],
    [null, 'unknown'],
  ] as const)('%s → %s', (status, outcome) => {
    expect(outcomeOf(status)).toBe(outcome);
  });
});
