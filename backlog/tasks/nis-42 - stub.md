---
id: NIS-42
title: >-
  Realm and gateway test hardening: real role holders, broader secret scrub,
  shell-proof compose, unique project; KB fix
status: Later
assignee:
  - platform
created_date: '2026-12-05 20:09'
updated_date: '2026-12-05 20:18'
labels:
  - sat
dependencies:
  - NIS-21
priority: medium
ordinal: 23000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: flagged (tests of class 1 and 2 guards). Deferred from NIS-21's review round 1 (PR #14). Each item is small; none blocks the demo.

- F3: test_realm.py's "mock-cis is the only client configured with account.internal" reads the test's own SERVICES dict. Query /admin/realms/demo-utility/roles/account.internal/users (and cis.internal) and assert the exact holders. If we do nothing: a NEW principal given account.internal goes unflagged by test-realm (listed clients and users are already caught).
- F5: the static scrub matches key names exactly. Match substrings (secret|password|credential|privatekey|certificate|salt) so an IdP clientSecret or LDAP bindCredential literal is caught. If we do nothing: a future IdP secret literal under 120 chars passes the check (push protection remains).
- F4: test-realm.sh's compose() does not unset exported stack variables, unlike lane-stack.sh. If we do nothing: a run from a shell that sourced .env or `lane-stack.sh env` fails loudly (wrong port or iss); rerun in a clean shell.
- F7: the fixed project upd-nis21-test and port 17498 let two concurrent runs tear down each other's Keycloak. If we do nothing: spurious FAILs when two runs overlap, never a false pass.
- F9: docs/knowledge-base.md (NIS-21 section) says the account REST API answers 204 to a refused account_id change. It answers 400 (204 only when the guard is removed). If we do nothing: a misleading line in the KB.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:18 ET, from NIS-21 review round 2: (R2-F1) also send ${PORTAL_ORIGIN}/evil as redirect_uri and require 400; say 'host' not 'exact' in the guard-proof README row. If we do nothing: a widened path wildcard passes CI (PKCE still required). (R2-F2) fail the log check when KC_LOG lacks a Keycloak startup marker (positive control). If we do nothing: an empty log capture reads as clean. (pre-existing) tools/dev/mvn is21 has the same pipefail + grep -q race. If we do nothing: the JDK check can misread.
<!-- SECTION:NOTES:END -->
