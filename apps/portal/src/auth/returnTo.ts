// Where to land after sign-in. The value rides in the OIDC `state` (which oidc-client-ts stores and
// checks), never in the callback URL, and is accepted only when it is a path on this origin.
// Anything else falls back to "/", so a crafted value can never redirect off-site.
//
// Two checks, each proven by its own failing test when deleted:
// 1. it must be written as a path ("/..."), not a relative or scheme URL;
// 2. resolved against this origin it must stay on this origin. This is what rejects "//host" and
//    "/\host" (browsers read both as protocol-relative), so no separate prefix test is kept.
export function safeReturnTo(raw: unknown, origin: string): string {
  if (typeof raw !== 'string' || !raw.startsWith('/')) return '/';
  let url: URL;
  try {
    url = new URL(raw, origin);
  } catch {
    return '/';
  }
  if (url.origin !== origin) return '/';
  // Never land back inside the sign-in flow itself.
  if (url.pathname === '/auth/callback' || url.pathname === '/sign-in') return '/';
  return url.pathname + url.search + url.hash;
}
