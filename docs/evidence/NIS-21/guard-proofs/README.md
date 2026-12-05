# NIS-21 guard proofs (each guard removed ALONE, its test seen to fail, then restored)

| Guard | How removed | Failing check | File |
|---|---|---|---|
| account_id admin-only | user profile edit += user | jordan's change attempt sticks | guard-proofs-realm.txt |
| PKCE S256 required | portal attribute cleared | no-challenge login gets a token | guard-proofs-realm-pkce.txt |
| portal account-api audience | mapper deleted | jordan's aud lacks account-api | guard-proofs-realm.txt |
| default roles hold no app role | customer added to default-roles | ops has customer; composite check | guard-proofs-realm.txt |
| login by email off | loginWithEmailAllowed true | email login succeeds | guard-proofs-realm.txt |
| portal direct grants off | directAccessGrantsEnabled true | password grant 200 | guard-proofs-realm.txt |
| no Keycloak event log listener | eventsListeners [jboss-logging] | typed email in the log (guard_proofs' grep; round 1: test-realm.sh's own check, after its pipefail fix) | guard-proofs-static-log.txt, guard-proofs-round1.txt |
| portal redirect URI exact | redirectUris ["*"] (round 1) | lookalike redirect_uri gets 200, not 400 | guard-proofs-round1.txt |
| static scrub | planted KeyProvider privateKey; literal secret | static check fails | guard-proofs-static-log.txt |
| raw-URI reject rule | `if ($bad_uri)` deleted | `..;`, `%5c`, `;`, `\` reach an upstream | guard-proofs-gateway.txt |
| upstream CORS hidden | proxy_hide_header deleted | foreign origins get the upstream's ACAO | guard-proofs-gateway.txt |
| explicit /internal/ 404 | block deleted | **no failure**: redundant with the default `location /` 404, which is the real guard (no location proxies /internal). Kept as the named rule. | guard-proofs-gateway.txt |

After every realm proof the guards were restored and the full live run passed ("after restoring").
The first realm run (not kept) failed in cascade: the account_id check's write had stuck, so
test_realm.py now restores jordan's account_id whenever an attempt changes it.
