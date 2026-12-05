"""Run from the worktree with .env sourced: WT=$PWD KC_URL=http://127.0.0.1:17498 KC_ISSUER=http://localhost:17498/realms/demo-utility
PORTAL_ORIGIN=http://localhost:5183 python3 -I guard_proofs.py, against `tools/dev/test-realm.sh --keep`."""
"""Prove each realm guard: remove ONLY it via the admin API, run the live checks, list what fails, restore."""
import sys, json, os, subprocess, copy
sys.path.insert(0, os.environ["WT"] + "/tools/dev"); import test_realm as t
B = os.environ["KC_URL"]; R = "demo-utility"
def adm(): return {"Authorization": "Bearer " + t.admin_token(B), "Content-Type": "application/json"}
def get(path): st, _, b = t.call(t.opener(), B + "/admin/realms/" + R + path, headers=adm()); assert st == 200, (path, st); return json.loads(b) if b else None
def send(path, body, method="PUT"):
    st, _, b = t.call(t.opener(), B + "/admin/realms/" + R + path, json.dumps(body).encode() if body is not None else None, adm(), method); assert st in (200, 201, 204), (path, st, b[:200])
def client(cid): return get("/clients?clientId=" + cid)[0]
def run():
    p = subprocess.run([sys.executable, "-I", os.environ["WT"] + "/tools/dev/test_realm.py", "--live"], capture_output=True, text=True)
    return [l for l in p.stdout.splitlines() if l.startswith("FAIL")]

def g_profile():
    prof = get("/users/profile"); orig = copy.deepcopy(prof)
    for a in prof["attributes"]:
        if a["name"] == "account_id": a["permissions"] = {"view": ["admin", "user"], "edit": ["admin", "user"]}
    send("/users/profile", prof); return lambda: send("/users/profile", orig)
def g_pkce():
    c = client("portal"); o = copy.deepcopy(c); c["attributes"].pop("pkce.code.challenge.method", None); c["attributes"]["pkce.code.challenge.method"] = ""
    send("/clients/" + c["id"], c); return lambda: send("/clients/" + o["id"], o)
def g_portal_aud():
    c = client("portal"); m = [m for m in c["protocolMappers"] if m["protocolMapper"] == "oidc-audience-mapper"][0]
    send(f"/clients/{c['id']}/protocol-mappers/models/{m['id']}", None, "DELETE")
    m2 = {k: v for k, v in m.items() if k != "id"}
    return lambda: send(f"/clients/{c['id']}/protocol-mappers/models", m2, "POST")
def g_default_roles():
    role = get("/roles/customer"); send("/roles/default-roles-demo-utility/composites", [role], "POST")
    return lambda: send("/roles/default-roles-demo-utility/composites", [role], "DELETE")
def g_email_login():
    r = get(""); send("", {"loginWithEmailAllowed": True}); return lambda: send("", {"loginWithEmailAllowed": False})
def g_direct_grants():
    c = client("portal"); o = copy.deepcopy(c); c["directAccessGrantsEnabled"] = True
    send("/clients/" + c["id"], c); return lambda: send("/clients/" + o["id"], o)

# The full run (guard-proofs-realm.txt) used all six; the PKCE rerun (guard-proofs-realm-pkce.txt)
# used only g_pkce, after test_realm.py stopped sending a verifier on the no-challenge login.
for name, g in [("account_id admin-only (user profile)", g_profile), ("PKCE S256 required", g_pkce),
                ("portal account-api audience mapper", g_portal_aud), ("default roles hold no app role", g_default_roles),
                ("login by email off", g_email_login), ("portal direct grants off", g_direct_grants)]:
    undo = g()
    fails = run()
    undo()
    print(f"\n## guard removed: {name}\n" + ("\n".join(fails) if fails else "NO FAILURE (guard not proven)"))
print("\n## after restoring every guard:\n" + ("\n".join(run()) or "all passed"))
