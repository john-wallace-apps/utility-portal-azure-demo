# NIS-15 counsel: Architect

NIS-15 is the Account Service's billing reads and address check, served through the Mock CIS internal API. I read the plan at 7f3126e and checked it against architecture.md §1-§6, account-api.openapi.yaml and cis-internal.openapi.yaml (both RATIFIED by NIS-4), lanes.md, mock-cis `SecurityConfig`, and the NIS-14, NIS-18, NIS-19, NIS-26, NIS-27 and NIS-41 cards. I used the Investigator's corrections throughout.

## Read

The core shape is right, and it matches the seams the contracts already designed:
- The plan passes the CIS responses through. `BillingSummary` says "served by the CIS (internal) and passed through", and `AccountSummary` is `allOf` BillingSummary plus the open-request fields. One home per shape, and no records.
- The address check is forwarded, so the CIS stays the one home of the address rules.
- The CIS URL is built from a URI template after a pattern check.

Three things do not hold as written.

## Ranked changes (at most three)

**1. Frame challenge: the outbound service token is a shared concern, so its home is `service-security`, not account-service.**

Per §5, three services call `cis-internal`: the Account Service (this card), the Notification Worker (NIS-18, which looks up contact emails) and the Payment Processor (NIS-19, In Progress in Data now). Each would build its own client-credentials client. Each would also need its own Azure switch, which NIS-26's note says is to be decided "with Services (NIS-15)". As planned, the first copy lands here, a second lands in NIS-19 this week, and the managed-identity switch has to be built three times.

The better shape is the outbound twin of `ServiceJwt`. A small `ServiceTokens` factory in `service-security` builds the `ClientHttpRequestInterceptor` from one property set: token-uri, client-id, client-secret, **scope**, and a `token-source` switch with the value `client-credentials` today. `CisClient` takes the interceptor as a bean and never builds OAuth2 internals itself.

Two Azure points come with this:
- **Add `CIS_TOKEN_SCOPE` now.** Entra client credentials need `api://<cis-internal>/.default`, and Keycloak runs fine without it. Without the key, "switch by configuration only" (NIS-26) is false.
- **Record the direction on NIS-26.** architecture.md §5 already says "in Azure a managed identity with an Entra app-role assignment". A Key Vault-referenced client secret would depart from that, so it needs an architecture line or an ADR, not a quiet choice on Monday. The managed-identity source itself stays NOT DOING (about 20 lines plus azure-identity, in NIS-26).

Grade (what-already-knows-this §3): three planned holders of one concern, but no measured signal yet (forest is not adopted and the code does not exist), so **MINOR**, fixed in the card. Cost: about 40 to 60 lines move into `service-security` instead of account-service, net about +20 with its test, and the size stays L. `service-security` has no lane row today (Investigator). NIS-21's promised card puts it in Services, which is this lane. Send a one-line note to NIS-19 and NIS-18: reuse it, don't copy it.

**2. Decoder audiences `[account-api, account-internal]`, as mock-cis does. This resolves the Investigator's claim 4.**

With `[USER_AUDIENCE]` only, every service token is 401 at the decoder. Both the contract ("a service token gets 403", line 22) and §5 ("an internal token on `/api/**` is 403") then fail. The Account Service's own internal audience is `account-internal` (§5 table, held only by Mock CIS), and NIS-14 adds it anyway. Accept it in the decoder now, and refuse it on `/api/**` with the existing `AudienceAndRole`. The tests change to:
- an `account-internal` service token on `/api/**` gets 403;
- a `cis-internal` token gets 401, because it was never addressed to this service.

NIS-14 then adds only the `/internal/**` matcher. Cost: one list element and one test.

**3. One home for the account claim: `CurrentAccount` owns the name, the pattern and the extraction.**

As planned, the claim name and the `^\d{4}-\d{4}-\d{2}$` check live in a `SecurityConfig` authorization manager, and the read lives in `CurrentAccount`: two places that know the claim. Make `CurrentAccount.from(jwt) -> Optional<String>` the only reader, and have the authorization manager call it. NIS-26's Entra fallback ("map oid to the account server-side") then plugs into one class. A related point, same principle: write "open request" once, as a constant (non-terminal = not CONFIRMED or REJECTED, per §3.1), next to where NIS-14's status machine will live. A literal list in one SQL string becomes a second home the day NIS-14 lands. Cost: about 10 lines.

## Seam notes (no extra work, but the plan text must change)

- **503 is outside the ratified contract.** I accept serving it: no listed status fits, and the portal handles any non-2xx. But it is a departure from a ratified seam, so:
  - put an explicit note on NIS-41 (the gated contract-wording card) rather than "can ride";
  - check the 503 body against `components/schemas/Problem` directly, so it conforms even though the operation does not list the status.
- **AC #4 has no endpoint in this card** (Investigator claim 25). The identical-422 test's one home is NIS-14. Reword AC #4 to "the `owned()` lookup gives the same empty result for unknown and foreign ids", or move it to NIS-14.
- **Fix the false statements in the plan:**
  - NIS-27 holds no account-scoping policy, so drop it from the holders;
  - NIS-14 has no seed-switch item, so add the note to NIS-14 or the account seed never loads;
  - `ACCOUNT_SERVICE_CLIENT_SECRET` and the `account-service` client come from NIS-21, which is unmerged, so name it as the source;
  - `traceparent` on every response is NIS-22's; say so under inherited rules.
- **Lanes:** Data owns Flyway migrations. Running them at startup as `account_svc`, with no new migration, stays in lane.
- **Azure survival** is otherwise sound: there is no localhost default, blank fails startup, and every value comes from env.

## Slope verdict

The plan adds one service's worth of code, but its token code sets the pattern three services will copy. Without change 1, the slope is three hand-rolled token clients and three Azure switches by Monday. With change 1, it is flat.

## Recommendation

Go, with changes 1 to 3 written into the plan before code, and the seam-note fixes made on the card. The size stays L, at about 380 code lines.

## What would change my mind

- **On change 1:** if NIS-19 or NIS-18 confirm they will not call the CIS with their own token in this sprint (for example, the processor posting through a different path), the shared home is premature. Then keep it in account-service, with a "second caller moves it to service-security" note.
- **On change 2:** if the realm (NIS-21) issued `account-api` to service clients, the decoder alone would already give 403. It does not: `account-service` gets `cis-internal`.
