# NIS-4 counsel: Risk steward (plan mode, 2026-12-05)

Material: the NIS-4 plan, the UI restatement and the Services resolutions at 05b3b80; the Investigator's report.
I also read NIS-16, NIS-19, `payment-file.md`, `database.md`, `events.md` and `architecture.md` §3.2 and §5.

## Read

On the customer side the plan is sound for never-exempt class 2. The account comes from the token. A missing
`account_id` claim gives 403 (fails closed). A cross-account id gives 404. Idempotency keys are scoped per
account, so a replay cannot return another account's body. Ops needs `ops-admin`, and `/internal/**` sits in its
own file. I have nothing to add there.

The one part that **cannot be undone** is in the file the plan says least about: `POST /internal/payments:batch`
(class 3). Plan item 2 gives it one line, so the yaml will copy the draft's "per-row result POSTED or DUPLICATE".
Two failure walks:

1. **A row with no outcome.** `ACCOUNT_NOT_FOUND` is a quarantine code (`payment-file.md`), and only the CIS can
   decide it: the Payment Processor has no access to the `cis` schema (`database.md`: "none, posts through the CIS
   batch API"). The processor sends a batch of 500 rows, and one row's account is unknown. With only POSTED and
   DUPLICATE available, the CIS can either fail the whole batch, or drop the row, or hit a foreign-key error:
   - If it fails the whole batch, the run is stuck and retries forever.
   - If it drops the row, the row is lost without an outcome (class 3).
   - If it hits a foreign-key error, it is the first case.

   In none of these does `rows_posted + rows_quarantined = rows_total` hold (NIS-19 AC4).
2. **A retry reads as a duplicate.** The CIS commits a batch, but the response is lost (a timeout, or a crash
   before the processor records it). The processor retries, as NIS-19 AC3 requires, and the CIS correctly answers
   DUPLICATE for all 500 rows, as NIS-16 AC1 requires. The processor cannot tell "posted by my own earlier attempt"
   from "posted by an earlier file". So it quarantines 500 real payments as `DUPLICATE_PAYMENT_ID` and publishes
   no `payment.posted.v1`. The customer's payment never reaches the activity feed. Ops sees 500 false duplicates
   and might "reprocess" them. The ledger stays correct, but each row's outcome is wrong, and that outcome is
   published.

**Board gap (class 3 seam):** NIS-19 (Payment Processor, Data lane) calls this endpoint but depends only on NIS-5,
6 and 7, not NIS-4. As the board stands, Data would build the caller against the draft.

**Conflict to raise with John, not NIS-4's to fix:** never-exempt class 4 forbids addresses "into events".
`events.md` puts `start.address`, `finalBill.address` and `meterAccess.phone` in `service-request.requested.v1`.
The plan says the POST body mirrors that payload. Either the class means "beyond the consumers that need it", or
the event must change. This must be settled before NIS-5 (events contract) is ratified, or every event consumer
inherits the ambiguity.

## Smallest version that is right (about 30-50 more yaml lines; no change to the size band)

1. **The batch endpoint's semantics in `cis-internal.openapi.yaml`:**
   - exactly one result per request row, keyed by `paymentId`;
   - result values `POSTED | DUPLICATE | ACCOUNT_NOT_FOUND`;
   - a DUPLICATE carries the original posting's `runId` and `postedOn`. The ledger already has `run_id` and
     `posted_at`, and the design's "already posted on {date}" text needs `postedOn` too;
   - the same `paymentId` with a different amount or account is still DUPLICATE, and the ledger is never updated;
   - more than 500 rows gives 422 for the whole batch, with nothing posted;
   - a 5xx means nothing was committed, or the batch is safe to resend (idempotent).

   NIS-19 then rules: "DUPLICATE whose `runId` is my run = already posted by me". That rule is NIS-19's design;
   the contract only has to carry the data. Add **NIS-4 to NIS-19's dependencies** (one card-lock edit).
2. **Name the internal scope:** the OAuth2 client-credentials scheme states one required scope or app role (e.g.
   `cis.internal`). NIS-16 AC3 ("reject a customer token") then has a concrete check: a customer token from the
   same Keycloak issuer must fail on audience or role, not only on network reach.
3. **One holder for the account claim:** `architecture.md` §5 says "the token's subject"; the contract says claim
   `account_id`. Fix §5 in this PR. In Azure the fallback, if Entra cannot issue `account_id`, is a server-side
   mapping from `sub` to account, never a client-supplied value; say so in the .md. Put one more sentence in the
   Problem schema: `detail` and `errors[].message` never echo submitted values (no addresses into gateway or APIM
   logs), and examples hold no tokens or client secrets.

## Slope and ceremony

Points 1 and 2 add nothing new; they make an existing guard (the ledger key, NIS-16 AC3) carry an outcome. I see no
ceremony to add elsewhere. A contract card has no executable guard to prove by deletion, so lint and the
generator's own test are enough. The deletion proofs belong to NIS-14 (Account Service), NIS-16 (Mock CIS),
NIS-17 (ops endpoints) and NIS-19 (Payment Processor). Do not add contract tests here for class 2.

## Recommendation

Fix 1 and 2 on this card before ratifying: once lanes build on POSTED|DUPLICATE, changing it is a gated contract
card, and the failure is a mis-stated payment outcome. Point 3 is a one-line doc fix in the same PR. Send the
class 4 versus `events.md` conflict to John as its own question.

**What would change my mind:**
- On 1: the CIS also gets a way for the processor to learn `ACCOUNT_NOT_FOUND` before posting, and processor
  retries are proven to reuse a durable per-row record. Then the result enum could stay as the draft has it.
- On 2: internal ingress is proven unreachable from the gateway and from the host, in both environments. Then
  naming the scope matters less, though it is still nearly free.
