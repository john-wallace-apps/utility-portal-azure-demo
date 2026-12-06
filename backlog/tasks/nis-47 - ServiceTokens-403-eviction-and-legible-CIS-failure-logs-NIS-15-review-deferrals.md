---
id: NIS-47
title: >-
  ServiceTokens 403 eviction and legible CIS failure logs (NIS-15 review
  deferrals)
status: Services
assignee:
  - services
created_date: '2026-12-05 21:22'
updated_date: '2026-12-05 21:22'
labels: []
dependencies:
  - NIS-15
priority: medium
ordinal: 28000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: unflagged (behaviour on failure paths and logging; no auth decision changes). Counsel: no (S). Plan on this card before code.

From NIS-15's review round 1 (PR #16), two DEFERs:

1. **F2: a CIS 403 does not drop the cached service token.** ServiceTokens' javadoc, the knowledge base and the NIS-15 PR say "a 401 or 403 drops the cached token". In Spring Security 6.5.11 only a 401 does: the interceptor maps 403 to insufficient_scope, and the default remover keeps only invalid_token and invalid_grant. Fix: a RemoveAuthorizedClientOAuth2AuthorizationFailureHandler that also removes on insufficient_scope (about 3 lines), with a test (CIS 403, then the next call fetches a fresh token), and correct the wording. If we do nothing: after a realm role fix the service stays at 503 until the token nears expiry (up to about 5 min), and the knowledge base misleads NIS-18 and NIS-19, which reuse ServiceTokens.
2. **F3: every CIS 404 becomes a 403, logged only as "Refused: AccountUnknown"; a RestClientException logs only its outer class.** A wrong CIS_BASE_URL (for example a trailing /internal in Azure) reads as an access problem. Fix: log "CIS 404" distinctly, and walk to the root cause class as reason() does for OAuth2 (about 5 lines). The 404 → 403 mapping itself stays (NIS-15's plan). If we do nothing: a misconfigured CIS URL on the first Azure deploy sends the operator to IdP claims instead of the URL.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A CIS 403 drops the cached service token; the next call fetches a new one (test, proven by deletion)
- [ ] #2 ServiceTokens javadoc and the knowledge base say exactly which statuses evict
- [ ] #3 A CIS 404 and a transport failure each log a distinguishable reason with no body (test)
<!-- AC:END -->
