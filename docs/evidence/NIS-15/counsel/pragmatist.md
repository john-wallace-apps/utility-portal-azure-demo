# NIS-15 counsel: Pragmatist

Plan read at 7f3126e, with the Investigator's corrections taken as fact. Clock: Sat 2026-12-05 15:21 ET.

## Read

The core of the plan is already small and right. It passes CIS bodies through as JsonNode, forwards the address check, uses Spring's
client-credentials support, and reads the account in one place. Each choice removes code rather than adding it. Three things are off.
First, the size is low. Second, the plan builds one piece for a later card. Third, its Done line depends on another lane's unmerged
card.

**Size.** The plan says "about 350 code lines". As a measured reference, mock-cis main is about 760 lines including payments, and its
billing, security and advice parts come to about 400. My count for this plan, by part:

| Part | Lines |
|---|---|
| SecurityConfig | 60 |
| CurrentAccount | 25 |
| CisClient + OAuth2 config | 110 |
| Controller | 70 |
| OpenRequests | 30 |
| ProblemAdvice | 70 |
| ServiceAddresses | 25 |
| yml + pom | 60 |
| TestIdp overload | 15 |

That is about 465 main lines. Flagged tests come on top: mock-cis's tests are about 610 lines, and I expect 450-550 here. The total
stays in L. Re-state the plan's figure as about 450-500 main lines, with tests counted separately. Keep the trigger at 700 main lines.
It will grow in two places: the OAuth2 client wiring and the WireMock timeout and connection-refused fixtures.

**Calendar.** The card fits Saturday evening only if nothing outside the card holds it. NIS-14 (service requests, outbox, results
consumer) is also a Saturday card and bigger. Sunday is the local end-to-end day.

## Smallest right version (about 430 main lines)

The plan as written, with three changes ranked below.

1. **Do not let Done wait on NIS-21 (Keycloak realm, Platform, In Progress, unmerged).** Investigator #15 and #17: the realm, the
   `account-service` client and its secret exist only on the NIS-21 branch. The compose `account-service` and `mock-cis` containers
   run only under the `platform` profile. The Done line "driven on the Services lane stack with real Keycloak tokens against the
   real Mock CIS" therefore cannot hold until another lane merges.
   - Change: Done is the WireMock suite plus the production decoder (TestIdp) and real Postgres. Drive the real stack when NIS-21 is
     on main, either in this card if it has landed by then or as the first step of NIS-14.
   - If we do nothing: the card sits In Progress waiting on Platform, and the WIP limit blocks NIS-14 behind it.
2. **Move `ServiceAddresses.owned` and AC #4 to NIS-14 (service requests).** Investigator #25: no operation in NIS-15 takes a
   `serviceAddressId`. The only consumer is NIS-14's POST, which already carries the identical-422 note (#21). Built here, it is an
   API with no caller, tested at a layer that is not the one the AC names.
   - This places a guard on its card. It does not trim one: the existence-oracle check stays, written once, at the HTTP level where
     the 422 is produced.
   - Change: edit AC #4 onto NIS-14 under card-lock.
   - Saves about 25 main and 40 test lines, plus one handoff note.
   - If we do nothing: about 65 lines are written now and probably reshaped when NIS-14 calls them.
3. **Optional, the author's call: summary returns `openRequestCount: 0, newestOpenRequest: null` until NIS-14.** The contract
   requires both fields (account-api.yaml line 900), and 0/null conforms.
   - Locally the table is empty until NIS-14 anyway, because there is no seed switch (#22).
   - The plan made up the set of "open" statuses (#14). The card that owns the request lifecycle should decide it.
   - Taking this drops the datasource, Flyway and Testcontainers wiring from this card. NIS-14 adds them anyway. Saves about 60 main
     and 40 test lines.
   - The cost is a must-do note on NIS-14. If it is forgotten, the demo shows "0 open requests" after a move. I lean slightly
     toward this change, but the plan's own reason (option c) is fair. Either way, record the status set somewhere other than the
     plan.

**Small things for the plan text (no size impact).**
- Fix the card header "Counsel: no (S card…)".
- Drop the NIS-27 APIM scoping claim (#18).
- Correct the 403 "not-authorised page" way out (#19). The portal shows a 403 as an ApiError, which is acceptable for a misconfigured
  account.
- Remove "NIS-14 adds the seed switch" (#22), or put the note on the card that owns the seed. Seed belongs to the Data lane.
- Add to NOT DOING: the Entra `oid` to account fallback (NIS-26 notes). If we do nothing: an Entra token without `account_id` gets
  403 on Monday, so NIS-26 must own it.
- The service-token 401 vs 403 point (#4) is a few lines in the decoder (accept `cis-internal` too, as mock-cis does). It is the
  Risk and Architect seats' to judge. I note only that it costs nothing in size.
- Cheap trim: "the token is fetched once and reused" tests Spring's cache, not our code. Keep "it carries the configured client id"
  and "CIS back → 200 without restart". The second already covers the stale-token risk.

**Not trimmed (never-exempt class 2 and 4):**
- every security test in the list, each proven by deleting its guard;
- the malformed-claim test with no CIS call;
- the log-safety marker test;
- the secret taken only from env.

## Slope

Flat to good. It reuses service-security and ContractOracle and creates no second home for the CIS shapes. The one accepted
duplicate, about 8 lines of the fixed-500 handler, is the right call. The slope only tilts where the card builds for NIS-14
(changes 2 and 3).

## Recommendation

Go with changes 1 and 2. Change 3 is the author's choice. Re-state the size as about 450 main lines plus tests, with the trigger at
700 main lines.

## What would change my mind

- If NIS-21 merges before this card's build ends, change 1 is moot: drive the real stack here.
- If NIS-14 slips to Sunday or later, change 3 flips. Read the table now, so the summary is right whenever requests appear.
- If NIS-14's author would rather receive a tested `owned()` than write it, keep change 2's code here. The HTTP-level AC still
  moves.
