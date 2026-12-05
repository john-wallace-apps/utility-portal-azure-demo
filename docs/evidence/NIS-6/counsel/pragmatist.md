# NIS-6 counsel: Pragmatist (2026-12-05)

Material: NIS-6 (database schema, logins, grants, seed) plan v1 at 9c4820d; `database.md` at 9c4820d; the Investigator's report (its corrections are taken as fact).

## Read

The plan is the right shape and is about the right size. Init script plus three V1s plus a seed is about 390 lines of SQL and shell, against an L band of 301 to 1,000. It builds only what the seam needs, and its NOT DOING list is sound, apart from one deferral that has no home. The risk to Saturday is not over-building. It is that the schema lands short of NIS-4 (the Account API contract, still In Progress) and needs a gated V2 plus a contract card on Sunday. A column added now costs about 2 lines. The same column after merge costs a contract card and John's word.

## Smallest version that is right (about 420 SQL and shell, 40 pom, 350 to 400 tests)

What the plan already has, with these trims and fixes:

1. **Drop `db/migration/<schema>/`. Use Spring's default `db/migration` and `db/seed`.** Each service ships only its own jar, so classpath locations cannot collide. The test module reads three different directories through `filesystem:`, so it cannot collide either. The default matches architecture.md:141 (no doc change), and the Services wiring then needs no `locations` property unless the seed is on. This saves one doc edit and one property per service.
2. **Seed as `R__seed.sql` in the seed location, not `V1000__`.** The Investigator showed (claim 15) that V1000 makes every later `V2__` fail validation unless `outOfOrder` is set. That would fail on the first schema change on Sunday or Monday. Repeatables run after all versioned migrations and never block them. Write the seed idempotently with `ON CONFLICT DO NOTHING`. It is the same size.
3. **Cut "revoke CREATE on public".** PG 16 already denies it (claim 12). One line less, and one less thing to explain on Azure.

Close these at plan time, at about 20 lines in total:

- **NIS-4 columns that have no home yet:** the statement month, payment `posted_on` (the file date, as distinct from `paid_on`), `payment_run.started_at` and `status_reason`, and `quarantined_row.detail`. Also decide whether `activity` stores display strings (the contract) or data only (NIS-4 D4). Take only what the accepted NIS-4 restatement names. Anything NIS-4 has not settled goes into the Services restatement (AC #5), not into guesses.
- **Name the seeded payment ids** (for example `BANK-20261202-000117`, from events.md) and write them on NIS-7 (the payment file contract and sample files). This costs 0 lines. Without it, dropping `PAY-20261202.csv` either quarantines the demo row or posts it twice. That is class 3, so it is not mine to trim (the Risk seat owns it). I flag it only because it costs nothing now.
- **Balance rule:** endorse the ledger rule for John. It is simpler and it matches the design. NIS-16 AC #4 must be edited in the same breath (a second holder, claim 2). That is a single board edit.

## Deferrals (each with "if we do nothing")

- Service wiring (Services lane). *If we do nothing:* the Services lane's first card for each service adds about 5 properties. This deferral is fine.
- Seeded `payment_ops` runs. *If we do nothing:* the ops runs screen starts empty until the first file is dropped. Fine.
- SR-10482 (the open move request in the Overview design). *If we do nothing:* the feed shows one fewer row, and the live demo creates the move anyway. This is the User advocate's call, at about 10 lines.
- **Azure logins: this deferral has no home.** The plan says "the Platform lane's database card", but no such card exists (claim 20), and NIS-25 (Azure IaC) does not mention roles. *If we do nothing:* on Monday, Flyway on Azure has no `account_svc`, `cis_svc` or `payment_svc` to run as, and Azure Monday has a 6 PM decision point. Fix: put a stub card in the Platform lane now, or a scope note on NIS-25, saying the init script runs against Flexible Server as admin. Whether to use Entra or password logins is for the Operator and Security seats.

## Size honesty and the re-plan trigger

The SQL estimate is honest. It will grow in two places: the NIS-4 columns (counted above), and the tests. Ten groups plus a deletion proof for each guard is closer to 400 lines than 300. There are three costs the plan does not list:

- one `COPY db-schema-tests/pom.xml` line in `services/Dockerfile`, without which every image build breaks (claim 11);
- `docker compose down -v`, or a new volume, before the drive step, because the existing `postgres-data` volume skips initdb (claim 17);
- telling Platform that `local/postgres/` is their path (claim 10).

**The trigger at 2,000 lines is five times the estimate. Set it at about 800 code lines** (twice the estimate), or at any NIS-4 change that adds a table. That matches the project gate "code past about 2x the planned band", which is read against the estimate, not the top of the band.

## Calendar

This is a Saturday card. It fits Saturday if NIS-4 settles today. Watch the circular wait: NIS-4's column set and this card's AC #5 restatement each wait on the other. I suggest the Data and Services lanes settle both in one exchange, rather than holding NIS-6 for NIS-4 to ratify.

## Slope

Clean. One holder and no new mechanism. Trims 1 and 3 delete things.

## Recommendation (ranked)

1. Seed as `R__` in the seed location, and the re-plan trigger at about 800 lines.
2. Put the NIS-4 columns and the named payment ids in V1 now. Edit NIS-16 AC #4 together with the balance decision.
3. Give the Azure-logins deferral a home on the board today, and use the default `db/migration` folders.

**What would change my mind.** If NIS-4 cannot settle today, I would ship V1 at the plan's current column set and take the gated V2 card on Sunday. That is cheaper than holding five blocked cards. If Flyway 11.7 handles a high-version seed without `outOfOrder` in some setting I have not seen, trim 2 is moot.
