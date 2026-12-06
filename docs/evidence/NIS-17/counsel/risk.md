# NIS-17 counsel: Risk steward (plan v1, board commit 4a8ddd2)

Written 2026-12-06. Uses the Investigator's corrections (claims 5, 6, 14 and the "leaves out" list).

## My read

The plan's never-exempt core is sound. Class 2 holds: NIS-16 already gates `/api/**` to account-api plus
ops-admin, with `denyAll` after it, so a route mapped in the wrong place fails closed. The decision
order is sound for "applied twice": a conditional update from PENDING, with the outbox row in the same
transaction, deterministic event ids, and dedup at the consumer. Clerk text stays out of the rejected
event because `ServiceRequestRejected` refuses non-canned text. I found one concrete class-4 path the
plan does not close, and one way the retry design quietly does the opposite of what it says.

## Findings (by how they go wrong)

**F1. Never-exempt, class 4: customer data in logs and in the `.dlt` topic, through a database error
message.** Here is how it happens:
1. The consumer inserts `work_item` with `payload` = the lookup's `details` (service address and
   contact preferences).
2. Any constraint failure on that insert puts the whole row in the Postgres error text. NIS-37's
   planned F4 CHECK on work_item (Investigator claim 5) makes one likely. pgjdbc 42.7.11 has
   `logServerErrorDetail` on by default, so `PSQLException`, and the Spring
   `DataIntegrityViolationException` that wraps it, both carry `Detail: Failing row contains (...)`.
3. `DefaultErrorHandler` logs that exception at ERROR on every attempt. After 3 attempts,
   `DeadLetterPublishingRecoverer` writes `kafka_dlt-exception-message` and `-stacktrace` headers,
   cause messages included, onto `service-requests.dlt`. Those headers are an event, kept for the
   topic's retention.

The reject path has the same leak: a failed decision update logs `reason_text` plus `payload` in the
500 stack trace. DeadLetters' javadoc says "consumers throw exceptions whose messages carry ids only",
but nothing in this design throws them: the driver writes the message. **Fix here, about 5 lines plus
a test:**
- set `spring.datasource.hikari.data-source-properties.logServerErrorDetail: false` in mock-cis
  `application.yml`. Same image, no env change;
- in `DeadLetters`, call `recoverer.excludeHeader(EX_MSG, EX_CAUSE, EX_STACKTRACE)` and keep
  `EXCEPTION`, the class name. This method exists in spring-kafka 3.3.16, checked with javap.

The second fix covers account-service and payment-processor too, and changes no behaviour.
**Test:** extend LogSafetyTest. Force a constraint failure with a MARKER address in the stubbed lookup
response, then assert MARKER is absent from the captured output and from the DLT record's headers.
Delete each line and watch the test fail. account-service writes the same kind of payload and should
get the same JDBC property. That is outside this card: card it at high if John prefers not to widen
NIS-17.

**F2. The transient-retry classifier will likely never match, which DLTs the requests it was meant to
protect.** The listener container hands the error handler a `ListenerExecutionFailedException` that
wraps your exception, and the back-off function receives that wrapper. So `transientType.isInstance(e)`
must walk the cause chain, or every `LookupUnavailable` gets 3 attempts and then the DLT. Also add the
token-endpoint failure (`OAuth2AuthorizationException` / `ClientAuthorizationException`, which the
Investigator found unclassified) to the transient type: otherwise Keycloak down for 3 s dead-letters
live requests. Correct the 403 reason (Investigator claim 6): a 403 never evicts the token, so it
retries every 60 s until someone fixes the role. That is still the right call, because a stuck
request resumes on its own and a dead-lettered one does not. **Test it through a real container**
(Testcontainers Kafka, stub returning 500 then 200), not by unit-testing the function. It is a
flagged path (outbox and processed_event handling), and this test is what proves the guard.

**F3. Write decide-once tests that deleting a guard can fail.** Confirm and confirm share an event id,
so ON CONFLICT already hides a second confirm, and deleting `AND status = 'PENDING'` would pass a
confirm-twice test. The decisive cases are **confirm then reject**, **reject then confirm** and
**auto then clerk reject**: exactly one outbox row and a 409. The same applies to AC #4. The
`work_item.request_id` conflict is the guard that decides the outcome. The processed_event pre-check
is redundant with it, so give it one redelivery test, not its own deletion proof. That is ceremony
avoided, not rigour dropped.

**F4. Auto-confirm: one bad item can stop the scheduler for good (not never-exempt).** Investigator
claim 14 shows that `payload->>'notifyEmail'` is NULL when the customer omitted the key. If the
50-item tick runs in one transaction and building the event throws, the whole tick rolls back, and
the next tick picks the same oldest item. Auto-confirm then halts, logging every second. Two fixes:
- take notifyEmail from the requested event, which carries a required boolean the producer already
  resolved, rather than a second copy of the default;
- commit each item in its own transaction.

Also, when the settings row is missing or unreadable, treat auto-confirm as OFF. A confirmation can't
be undone (the customer is told), so fail toward no decision.

## What cannot be undone here, and where the rigour goes

- **Published result events.** The customer's timeline moves and, after NIS-18, an email goes out.
  Rigour belongs on F3 and on the outbox-in-the-same-transaction rule. The plan has both.
- **The processed_event name.** The plan already fixes it.
- **A `V2__` migration applied to the Azure dev database.** The number collides with NIS-37
  (Investigator claim 5). Agree the number with Data before either card merges. Locally it is just a
  CI failure; once applied in Azure it is a repair job.
- Everything else (ops read endpoints, settings, the queue list) can be undone. Use plain happy-path
  and 403 tests there, with no extra machinery.

**Class 2 tests:** per route, check no token (401), a customer token (403), an account-internal
service token (401/403) and an ops-admin token (200). Prove the guard by deleting the matcher, as
planned. The customer-token case is the one a no-token probe cannot see.

**Class 1:** the compose lines must use `${MOCK_CIS_CLIENT_SECRET:-local-only-mock-cis}` (the existing
pattern, docker-compose.yml:149). Azure uses the managed identity (NIS-26), never a client secret in
app settings.

**Wrong URL returns 404 and the request goes to the DLT** (Investigator). It is not never-exempt
(class 3 covers payments). It is a demo nuisance with a visible log line. Leave it as a gap. If we
do nothing: a misconfigured URL dead-letters requests until someone replays them by hand.

## Smallest right version

The plan as written, plus F1 (about 5 lines plus a test), F2 (cause-walking and the token exception,
about 10 lines, plus a container test), F3 (test cases only) and F4 (about 10 lines). Size stays in
the L band.

## Slope

Neutral to good. F1 removes a whole class of leak in shared code rather than adding a check per
call site. Nothing here adds a rule or new state.

## Recommendation, ranked

1. **F1 goes to John as never-exempt:** fix it in NIS-17 (I recommend this: about 5 lines, shared
   code, and the card writes customer data), or card it at high.
2. F2: cause-walking classifier, token failures transient, a real-container test.
3. F3 and F4: decisive decide-once tests, notifyEmail from the event, per-item auto-confirm
   transactions.

**What would change my mind:**
- On F1: a test showing the Spring-translated exception message does not include pgjdbc's Detail in
  this stack. I am reasoning from pgjdbc's default and have not run it here.
- On F2: a container test showing the back-off function receives the unwrapped exception.
