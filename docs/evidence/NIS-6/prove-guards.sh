#!/bin/bash
# Prove each NIS-6 guard: break it in the working tree, run the test that should catch it, restore.
cd /Users/john/Desktop/Developer/AppsInc/Code/wt/NIS-6
CIS=services/mock-cis/src/main/resources/db/migration/V1__cis_schema.sql
PAY=services/payment-processor/src/main/resources/db/migration/V1__payment_ops_schema.sql
ACC=services/account-service/src/main/resources/db/migration/V1__account_schema.sql
BOOT=local/postgres/bootstrap.sql
prove() { # name file python-replace(old,new) test
  name=$1 file=$2 old=$3 new=$4 test=$5
  cp "$file" /tmp/nis6-guard.bak
  python3 - "$file" "$old" "$new" <<'PY'
import sys; p,o,n=sys.argv[1:]; s=open(p).read(); assert s.count(o)==1, (p,o); open(p,'w').write(s.replace(o,n))
PY
  out=$( (cd services && ../tools/dev/mvn -B -ntp -pl db-schema-tests -am verify -Dtest="$test" -Dsurefire.failIfNoSpecifiedTests=false) 2>&1)
  cp /tmp/nis6-guard.bak "$file"
  if echo "$out" | grep -q "BUILD FAILURE"; then
    echo "PROVEN  $name -> $test: $(echo "$out" | grep -m1 -E 'expected|Expecting|but was' | sed 's/^ *//' | cut -c1-90)"
  else
    echo "NOT CAUGHT  $name -> $test"
  fi
}
prove "cis.payment PK" $CIS "payment_id text PRIMARY KEY CHECK" "payment_id text CHECK" "ConstraintsTest#aPaymentIdPostsOnce"
prove "cis.payment FK to account" $CIS "account_id text           NOT NULL REFERENCES customer_account (id),
    amount     numeric(12, 2) NOT NULL CHECK (amount > 0)" "account_id text           NOT NULL,
    amount     numeric(12, 2) NOT NULL CHECK (amount > 0)" "ConstraintsTest#aPaymentNeedsAKnownAccount"
prove "payment amount > 0" $CIS "NOT NULL CHECK (amount > 0)" "NOT NULL" "ConstraintsTest#aPaymentAmountIsPositive"
prove "run finished <-> not RUNNING" $PAY "CONSTRAINT payment_run_finished CHECK ((status = 'RUNNING') = (finished_at IS NULL))," "" "ConstraintsTest#aRunningRunIsNotFinished+aFinishedRunIsNotRunning"
prove "run counts add up" $PAY "AND rows_posted + rows_quarantined = rows_total" "" "ConstraintsTest#aFinishedRunAccountsForEveryRow"
prove "posted run has counts" $PAY "OR (rows_total IS NOT NULL AND rows_quarantined IS NOT NULL
            AND" "OR (" "ConstraintsTest#aPostedRunHasItsCounts"
prove "rows_posted NOT NULL" $PAY "rows_posted      integer        NOT NULL DEFAULT 0" "rows_posted      integer        DEFAULT 0" "ConstraintsTest#postedCountAndAmountAreNeverNull"
prove "decided_by enum" $CIS "decided_by  text CHECK (decided_by IN ('AUTO', 'CLERK'))," "decided_by  text," "ConstraintsTest#decidedByIsAutoOrClerkNeverAPerson"
prove "decided item names who" $CIS " AND (status = 'PENDING') = (decided_by IS NULL))" ")" "ConstraintsTest#aDecidedItemSaysWhoDecided"
prove "no cross grant on customer_account (ADD forbidden)" $CIS "CREATE INDEX service_address_account" "GRANT USAGE ON SCHEMA cis TO account_svc; GRANT SELECT ON customer_account TO account_svc;
CREATE INDEX service_address_account" "GrantsTest#theOnlyCrossSchemaRightsAreCisReadingTheTwoRunTables"
prove "POSTED has no quarantined" $PAY "
            AND (status = 'POSTED') = (rows_quarantined = 0)" "" "ConstraintsTest#aPostedRunHasNoQuarantinedRows"
prove "rejected run says why" $PAY "    CONSTRAINT payment_run_rejected_reason CHECK (status <> 'REJECTED' OR status_reason IS NOT NULL)" "    CONSTRAINT payment_run_rejected_reason CHECK (true)" "ConstraintsTest#aRejectedRunSaysWhy"
prove "file_name unique" $PAY "file_name        text        NOT NULL UNIQUE," "file_name        text        NOT NULL," "ConstraintsTest#aFileIsRunOnce"
prove "idempotency key unique" $ACC "    CONSTRAINT service_request_idempotency UNIQUE (account_id, idempotency_key)" "    CONSTRAINT service_request_idempotency CHECK (true)" "ConstraintsTest#aRetriedSubmitDoesNotCreateASecondRequest"
prove "request status enum" $ACC "    status          text        NOT NULL CHECK (status IN ('SUBMITTED', 'CHECKED', 'SENT_TO_BILLING', 'CONFIRMED', 'REJECTED'))," "    status          text        NOT NULL," "ConstraintsTest#aRequestStatusIsOneOfTheApiEnum"
prove "rejection set iff REJECTED" $ACC "        (status = 'REJECTED') = (reject_reason_code IS NOT NULL)
        AND " "        " "ConstraintsTest#aRejectedRequestSaysWhyAndOnlyThen"
prove "timeline step once" $ACC "    CONSTRAINT service_request_step_once UNIQUE (request_id, step)" "    CONSTRAINT service_request_step_once CHECK (true)" "ConstraintsTest#aTimelineStepIsRecordedOnce"
prove "processed_event PK (account)" $ACC "    PRIMARY KEY (consumer, event_id)" "    CHECK (true)" "ConstraintsTest#anEventIsProcessedOncePerConsumer"
prove "cis read grant on run tables" $PAY "GRANT SELECT ON payment_run, quarantined_row TO cis_svc;" "" "GrantsTest#cisReadsTheRunTablesButCannotChangeThem"
prove "no broad grant (ADD forbidden)" $PAY "GRANT SELECT ON payment_run, quarantined_row TO cis_svc;" "GRANT SELECT ON ALL TABLES IN SCHEMA payment_ops TO cis_svc;" "GrantsTest#cisSeesNothingElseInPaymentOps"
prove "no write grant (ADD forbidden)" $PAY "GRANT SELECT ON payment_run, quarantined_row TO cis_svc;" "GRANT SELECT, INSERT, UPDATE, DELETE ON payment_run, quarantined_row TO cis_svc;" "GrantsTest#cisReadsTheRunTablesButCannotChangeThem+cisCannotInsertARun"
prove "cross-schema denial (ADD forbidden)" $PAY "GRANT USAGE ON SCHEMA payment_ops TO cis_svc;" "GRANT USAGE ON SCHEMA payment_ops TO cis_svc, account_svc; GRANT INSERT ON processed_event TO account_svc;" "GrantsTest#eachLoginReadsWritesAndCreatesOnlyInItsOwnSchema"
prove "no service-role membership (ADD forbidden)" $BOOT "ALTER ROLE account_svc SET search_path = account;" "ALTER ROLE account_svc SET search_path = account; GRANT cis_svc TO account_svc WITH INHERIT FALSE, SET TRUE;" "GrantsTest#noServiceLoginIsAMemberOfAnyRole"
prove "revoke CONNECT from PUBLIC" $BOOT "  EXECUTE format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database());" "" "GrantsTest#anyOtherLoginCannotConnect"
prove "bootstrap SET without INHERIT" $BOOT "WITH SET TRUE, INHERIT FALSE" "WITH SET TRUE, INHERIT TRUE" "GrantsTest#theBootstrapAdminDoesNotInheritServiceRights"
prove "schema owned by its login" $BOOT "CREATE SCHEMA IF NOT EXISTS cis         AUTHORIZATION cis_svc;" "CREATE SCHEMA IF NOT EXISTS cis         AUTHORIZATION cis_svc; GRANT ALL ON SCHEMA cis TO account_svc;" "GrantsTest#eachLoginReadsWritesAndCreatesOnlyInItsOwnSchema"
prove "login lands in own schema" $BOOT "ALTER ROLE cis_svc     SET search_path = cis;" "" "GrantsTest#eachLoginLandsInItsOwnSchema"
prove "seed: pinned payment id" services/mock-cis/src/main/resources/db/seed/R__seed.sql "('BANK-20261202-000117', '0000-1234-56',  96.20" "('BANK-20261202-000118', '0000-1234-56',  96.20" "SeedTest#thePinnedPaymentsArePosted"
