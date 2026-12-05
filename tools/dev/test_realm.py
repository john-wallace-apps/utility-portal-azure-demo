#!/usr/bin/env python3
"""test_realm.py: the demo-utility realm's guards (NIS-21), standard library only.

Two parts:
  --static <realm.json>        no key, hash or secret in the realm file (never-exempt class 1)
  --live                       against a running Keycloak, from env:
      KC_URL                   the base for token and admin calls (http://127.0.0.1:<port>)
      KC_ISSUER                the issuer tokens must carry (KC_HOSTNAME + /realms/demo-utility); the
                               browser login starts at its host, as a browser would (cookies are per host)
      PORTAL_ORIGIN            the portal origin the realm registered
      KEYCLOAK_ADMIN_PASSWORD, DEMO_USER_PASSWORD, <SVC>_CLIENT_SECRET   from .env
      INTERNAL_ISSUER          optional: the iss of a token fetched inside the compose network

Never prints a whole token, a password or a secret. Exit 0 = every check passed.
"""
import base64
import hashlib
import html
import json
import os
import re
import secrets
import sys
import urllib.error
import urllib.parse
import urllib.request

REALM = "demo-utility"
APP_ROLES = {"customer", "ops-admin", "cis.internal", "account.internal"}
SERVICES = {  # client id -> (secret env key, its one audience, its one role); architecture.md §5
    "account-service": ("ACCOUNT_SERVICE_CLIENT_SECRET", "cis-internal", "cis.internal"),
    "notification-worker": ("NOTIFICATION_WORKER_CLIENT_SECRET", "cis-internal", "cis.internal"),
    "payment-processor": ("PAYMENT_PROCESSOR_CLIENT_SECRET", "cis-internal", "cis.internal"),
    "mock-cis": ("MOCK_CIS_CLIENT_SECRET", "account-internal", "account.internal"),
}
INTERNAL_AUDS = {"cis-internal", "account-internal"}

failures = []


def check(cond, what):
    print(("ok   " if cond else "FAIL ") + what)
    if not cond:
        failures.append(what)


# ---------- static: the realm file holds no key material ----------

SENSITIVE_KEY = re.compile(r"^(secret|password|privatekey|certificate|secretdata|credentialdata|hashedsaltedvalue|salt|value)$", re.I)
PLACEHOLDER = re.compile(r"^\$\{[A-Z][A-Z0-9_]*\}$")
LONG_B64 = re.compile(r"[A-Za-z0-9+/=_-]{120,}")


def walk(node, path, out):
    if isinstance(node, dict):
        for k, v in node.items():
            walk(v, f"{path}.{k}", out)
            if isinstance(v, (str, list)) and SENSITIVE_KEY.match(k):
                for s in (v if isinstance(v, list) else [v]):
                    if isinstance(s, str) and s and not PLACEHOLDER.match(s):
                        out.append(f"{path}.{k} is a literal, not a ${{ENV}} placeholder")
    elif isinstance(node, list):
        for i, v in enumerate(node):
            walk(v, f"{path}[{i}]", out)
    elif isinstance(node, str) and LONG_B64.search(node):
        out.append(f"{path} holds a long base64-like run (key material?)")


def static(path):
    realm = json.load(open(path))
    found = []
    walk(realm, "realm", found)
    for f in found:
        check(False, f)
    comps = realm.get("components", {})
    check(not any("KeyProvider" in k for k in comps), "no KeyProvider component (Keycloak makes keys on import)")
    check("org.keycloak.userprofile.UserProfileProvider" in comps, "user profile component present (account_id admin-only)")
    check(not found, "every secret, password and credential value in the realm file is a ${ENV} placeholder")


# ---------- live helpers ----------

def env(k):
    v = os.environ.get(k)
    if not v:
        sys.exit(f"test_realm: {k} is not set")
    return v


def b64json(seg):
    seg += "=" * (-len(seg) % 4)
    return json.loads(base64.urlsafe_b64decode(seg))


def claims(token):
    return b64json(token.split(".")[1])


def auds(c):
    a = c.get("aud", [])
    return set([a] if isinstance(a, str) else a)


def roles(c):
    return set(c.get("realm_access", {}).get("roles", []))


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None


class LocalhostCookies(urllib.request.BaseHandler):
    """Keycloak marks its login cookies Secure. A browser sends Secure cookies to http://localhost (a
    secure context); http.cookiejar does not. This keeps name=value per host, as the browser would."""

    def __init__(self):
        self.jar = {}

    def http_request(self, req):
        c = self.jar.get(req.host, {})
        if c:
            req.add_unredirected_header("Cookie", "; ".join(f"{k}={v}" for k, v in c.items()))
        return req

    def http_response(self, req, resp):
        for h in resp.headers.get_all("Set-Cookie") or []:
            name, _, rest = h.partition("=")
            self.jar.setdefault(req.host, {})[name.strip()] = rest.split(";", 1)[0]
        return resp

    https_request, https_response = http_request, http_response


def opener():
    return urllib.request.build_opener(LocalhostCookies(), NoRedirect)


def call(op, url, data=None, headers=None, method=None):
    """-> (status, headers, body text); never raises on HTTP status."""
    body = urllib.parse.urlencode(data).encode() if isinstance(data, dict) else data
    req = urllib.request.Request(url, data=body, headers=headers or {}, method=method)
    try:
        r = op.open(req, timeout=60)
        return r.status, r.headers, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.headers, e.read().decode()


def token_endpoint(base):
    return f"{base}/realms/{REALM}/protocol/openid-connect/token"


def pkce_login(base, origin, username, password, challenge=True):
    """A browser's authorization-code + PKCE login. -> (token response dict or None, note)."""
    op = opener()
    verifier = secrets.token_urlsafe(48)
    q = {"client_id": "portal", "response_type": "code", "scope": "openid profile email",
         "redirect_uri": f"{origin}/auth/callback", "state": secrets.token_urlsafe(8)}
    if challenge:
        q["code_challenge"] = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
        q["code_challenge_method"] = "S256"
    st, hd, body = call(op, f"{base}/realms/{REALM}/protocol/openid-connect/auth?" + urllib.parse.urlencode(q))
    if st in (302, 303):
        loc = hd.get("Location", "")
        return None, "auth redirected: " + ("error=" + urllib.parse.parse_qs(urllib.parse.urlparse(loc).query).get("error", ["?"])[0])
    m = re.search(r'<form[^>]+id="kc-form-login"[^>]+action="([^"]+)"', body)
    if st != 200 or not m:
        return None, f"no login form (status {st})"
    action = html.unescape(m.group(1))
    st, hd, body = call(op, action, {"username": username, "password": password, "credentialId": ""})
    loc = hd.get("Location", "") if hd else ""
    if st not in (302, 303) or not loc.startswith(f"{origin}/auth/callback"):
        hint = "update-profile form" if "kc-update-profile" in body or "update-profile" in body.lower() else f"status {st}"
        return None, f"login did not return to the portal callback ({hint})"
    code = urllib.parse.parse_qs(urllib.parse.urlparse(loc).query).get("code", [None])[0]
    form = {"grant_type": "authorization_code", "client_id": "portal", "code": code, "redirect_uri": f"{origin}/auth/callback"}
    if challenge:  # without a challenge a verifier would be refused anyway, which would hide a PKCE-optional client
        form["code_verifier"] = verifier
    st, _, body = call(op, token_endpoint(base), form)
    return (json.loads(body) if st == 200 else None), f"token status {st}"


def client_token(base, client_id, secret):
    st, _, body = call(opener(), token_endpoint(base), {"grant_type": "client_credentials", "client_id": client_id,
                                                        "client_secret": secret})
    return json.loads(body).get("access_token") if st == 200 else None


def admin_token(base):
    st, _, body = call(opener(), f"{base}/realms/master/protocol/openid-connect/token",
                       {"grant_type": "password", "client_id": "admin-cli", "username": "admin",
                        "password": env("KEYCLOAK_ADMIN_PASSWORD")})
    return json.loads(body)["access_token"]


# ---------- live ----------

def live():
    base, issuer, origin = env("KC_URL").rstrip("/"), env("KC_ISSUER"), env("PORTAL_ORIGIN")
    pw = env("DEMO_USER_PASSWORD")
    browser = issuer.rsplit("/realms/", 1)[0]

    # Users, through the portal's real login (AC #2)
    tok, note = pkce_login(browser, origin, "jordan", pw)
    check(tok is not None, f"jordan signs in by PKCE and returns to {origin}/auth/callback ({note})")
    if tok:
        c = claims(tok["access_token"])
        check(c.get("iss") == issuer, "jordan's token iss is the browser-facing issuer")
        check(c.get("account_id") == "0000-1234-56", "jordan's access token carries account_id 0000-1234-56")
        check("customer" in roles(c), "jordan has role customer")
        check(not (roles(c) & (APP_ROLES - {"customer"})), "jordan has no ops-admin, cis.internal or account.internal")
        check("account-api" in auds(c) and not (auds(c) & INTERNAL_AUDS), "jordan's aud has account-api and no internal audience")
        check((c.get("name"), c.get("given_name"), c.get("email")) == ("Jordan Rivera", "Jordan", "j.rivera@example.com"),
              "jordan's access token has name, given_name, email (the Me contract)")
        check(c.get("azp") == "portal", "jordan's token was issued to the portal client")
        jordan_access = tok["access_token"]
    tok, note = pkce_login(browser, origin, "ops", pw)
    check(tok is not None, f"ops signs in by PKCE ({note})")
    if tok:
        c = claims(tok["access_token"])
        check("ops-admin" in roles(c), "ops has role ops-admin")
        check(not (roles(c) & (APP_ROLES - {"ops-admin"})), "ops has no customer, cis.internal or account.internal")
        check("account_id" not in c, "ops carries no account_id")
        check((c.get("name"), c.get("given_name"), c.get("email")) == ("Avery Patel", "Avery", "a.patel@example.com"),
              "ops's access token has name, given_name, email")
    check(pkce_login(browser, origin, "j.rivera@example.com", pw)[0] is None, "login by email is refused (no typed email reaches the logs)")
    check(pkce_login(browser, origin, "jordan", "wrong-" + pw)[0] is None, "a wrong password does not sign in")

    # The portal client: PKCE required, no password grant, only its own redirect URI
    tok, note = pkce_login(browser, origin, "jordan", pw, challenge=False)
    check(tok is None, f"an auth request without code_challenge is refused ({note})")
    st, _, _ = call(opener(), token_endpoint(base), {"grant_type": "password", "client_id": "portal",
                                                     "username": "jordan", "password": pw})
    check(st in (400, 401), f"the password grant on the portal client is refused (status {st})")
    st, hd, _ = call(opener(), f"{base}/realms/{REALM}/protocol/openid-connect/auth?" + urllib.parse.urlencode(
        {"client_id": "portal", "response_type": "code", "redirect_uri": "http://localhost:5183.evil.test/auth/callback",
         "code_challenge": "x" * 43, "code_challenge_method": "S256"}))
    # An accepted redirect URI answers 200 with the login form, so only a 400 proves the refusal.
    check(st == 400, f"a lookalike redirect URI is refused with 400 (status {st})")

    # Service clients: each holds exactly its audience and role (architecture.md §5)
    for cid, (key, aud, role) in SERVICES.items():
        t = client_token(base, cid, env(key))
        check(t is not None, f"{cid} gets a client-credentials token")
        if not t:
            continue
        c = claims(t)
        check(c.get("iss") == issuer, f"{cid}'s token iss is the same issuer as the browser's")
        check(auds(c) == {aud}, f"{cid}'s aud is exactly {aud} (got {sorted(auds(c))})")
        check(roles(c) & APP_ROLES == {role}, f"{cid} holds only {role} of the app roles (got {sorted(roles(c) & APP_ROLES)})")
    check(client_token(base, "mock-cis", "wrong-secret") is None, "a wrong client secret is refused")
    holders = [cid for cid, (_, _, r) in SERVICES.items() if r == "account.internal"]
    check(holders == ["mock-cis"], "mock-cis is the only client configured with account.internal")

    # Admin view: default roles grant no app role; jordan cannot change account_id
    adm = {"Authorization": "Bearer " + admin_token(base)}
    st, _, body = call(opener(), f"{base}/admin/realms/{REALM}/roles/default-roles-{REALM}/composites", headers=adm)
    check(st == 200 and not ({r["name"] for r in json.loads(body)} & APP_ROLES),
          "default-roles-demo-utility holds none of the four app roles")
    st, _, body = call(opener(), f"{base}/admin/realms/{REALM}/users?username=jordan&exact=true", headers=adm)
    jordan_id = json.loads(body)[0]["id"]
    if "jordan_access" in locals():
        acct = {"Authorization": "Bearer " + jordan_access, "Content-Type": "application/json", "Accept": "application/json"}
        st, _, body = call(opener(), f"{base}/realms/{REALM}/account/", headers=acct)
        rep = json.loads(body) if st == 200 else {}
        check(st == 200, f"jordan can read the account console API (status {st}), so the edit below is a real attempt")
        rep.setdefault("attributes", {})["account_id"] = ["0000-4410-77"]
        st, _, _ = call(opener(), f"{base}/realms/{REALM}/account/", json.dumps(rep).encode(), acct, "POST")
        _, _, body = call(opener(), f"{base}/admin/realms/{REALM}/users/{jordan_id}", headers=adm)
        now = json.loads(body).get("attributes", {}).get("account_id")
        check(now == ["0000-1234-56"], f"jordan's attempt to change account_id leaves it 0000-1234-56 (POST {st}, now {now})")
        if now != ["0000-1234-56"]:  # put it back, so one failed run never taints the next
            _, _, body = call(opener(), f"{base}/admin/realms/{REALM}/users/{jordan_id}", headers=adm)
            user = json.loads(body)
            user.setdefault("attributes", {})["account_id"] = ["0000-1234-56"]
            call(opener(), f"{base}/admin/realms/{REALM}/users/{jordan_id}", json.dumps(user).encode(),
                 {**adm, "Content-Type": "application/json"}, "PUT")

    internal = os.environ.get("INTERNAL_ISSUER")
    if internal is not None:
        check(internal == issuer, f"a token fetched inside the compose network carries the same iss ({internal})")


if __name__ == "__main__":
    args = sys.argv[1:]
    if args[:1] == ["--static"] and len(args) == 2:
        static(args[1])
    elif args == ["--live"]:
        live()
    else:
        sys.exit("usage: test_realm.py --static <realm.json> | --live")
    print(f"\n{'FAILED: ' + str(len(failures)) if failures else 'all passed'}")
    sys.exit(1 if failures else 0)
