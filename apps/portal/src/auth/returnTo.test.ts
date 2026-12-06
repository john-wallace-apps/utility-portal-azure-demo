import { describe, expect, it } from 'vitest';
import { safeReturnTo } from './returnTo';

const origin = 'https://portal.example.test';

describe('safeReturnTo (flagged: no open redirect after sign-in)', () => {
  it.each([
    ['/overview', '/overview'],
    ['/requests/SR-10482?tab=1#top', '/requests/SR-10482?tab=1#top'],
    ['/', '/'],
  ])('keeps the same-origin path %s', (raw, expected) => {
    expect(safeReturnTo(raw, origin)).toBe(expected);
  });

  it.each([
    '//evil.example',
    '//evil.example/overview',
    '/\\evil.example',
    '/\\evil.example/overview',
    'https://evil.example/overview',
    'javascript:alert(1)',
    'overview',
    '',
    ' /overview',
  ])('rejects %j', (raw) => {
    expect(safeReturnTo(raw, origin)).toBe('/');
  });

  it.each(['/auth/callback', '/auth/callback?code=x&state=y', '/sign-in', '/sign-in?from=x'])(
    'sends %j home, never back into the sign-in flow',
    (raw) => {
      expect(safeReturnTo(raw, origin)).toBe('/');
    },
  );

  it.each([undefined, null, 42, {}])('rejects a non-string %j', (raw) => {
    expect(safeReturnTo(raw, origin)).toBe('/');
  });
});
