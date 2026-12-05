#!/bin/bash
# NIS-7: prove each SampleFilesTest guard by planting the fault it guards against and watching it fail.
# Run from the worktree root. Each plant is undone (files restored from a copy) before the next.
set -u
cd "$(git rev-parse --show-toplevel)"
S=local/sample-files
API=contracts/account-api.openapi.yaml
tmp=$(mktemp -d)
cp $S/*.csv "$tmp/"; cp $API "$tmp/api.yaml"
restore() { rm -f $S/*.csv; cp "$tmp"/*.csv $S/; cp "$tmp/api.yaml" $API; }
# macOS (BSD sed -i ''). PROVEN only when the run's ONLY problems are assertion failures in the named
# test method: a setup error (container start, compile) is INCONCLUSIVE, never proof.
run() { # $1 name, $2 the test method that must fail, then the plant command
  local name=$1 method=$2; shift 2
  "$@"
  out=$( (cd services && ../tools/dev/mvn -B -q -ntp -pl db-schema-tests test -Dtest=SampleFilesTest 2>&1) )
  if echo "$out" | grep -q "Tests run:.*Errors: [1-9]"; then
    echo "INCONCLUSIVE  $name (errors, not assertion failures)"; echo "$out" | grep -m2 "ERROR\]" | sed 's/^/        /'
  elif echo "$out" | grep -q "^\[ERROR\]   SampleFilesTest\.$method:"; then
    echo "PROVEN  $name"; echo "$out" | grep -E "^\[ERROR\]   SampleFilesTest\.$method:" -A1 | head -2 | sed 's/^/        /'
  else
    echo "NOT CAUGHT  $name (expected SampleFilesTest.$method to fail)"
  fi
  restore
}
run "duplicate row drifts from the seeded payment (amount)" theDuplicateRowRepeatsASeededPaymentExactly sed -i '' 's/^BANK-20261203-000877,0000-4410-77,120.00/BANK-20261203-000877,0000-4410-77,121.00/' $S/PAY-20261204.csv
run "a good row on an account the seed lacks" everyOtherRowIsGood               sed -i '' '3s/,0000-[0-9-]*,/,0000-9981-02,/' $S/PAY-20261204.csv
run "a live sample reuses a seeded run's file name" noLiveSampleIsASeededRun         cp $S/PAY-20261206.csv $S/PAY-20261202.csv
run "a good amount changes (total is off)" theDemoFileHasTheExamplesCountsAndTotal                sed -i '' '3s/\.\([0-9]\)\([0-9]\),/.\1X\2,/; 3s/X0/1/; 3s/X1/2/; 3s/X2/3/; 3s/X3/4/; 3s/X4/5/; 3s/X5/6/; 3s/X6/7/; 3s/X7/8/; 3s/X8/9/; 3s/X9/0/' $S/PAY-20261204.csv
run "a second row pays the demo account" theCleanFileIsAllGoodAndNeverPaysTheDemoAccount                    sed -i '' '4s/,0000-[0-9-]*,/,0000-1234-56,/' $S/PAY-20261206.csv
run "a payment id repeats across samples" paymentIdsAreFreshAcrossTheSamples                   sed -i '' '2s/^BANK-20261206-000001/BANK-20261204-000001/' $S/PAY-20261206.csv
run "the API example's total changes (one home)" theDemoFileHasTheExamplesCountsAndTotal            sed -i '' "s/postedAmount: '171306.18'/postedAmount: '171306.19'/" $API
run "the bad-header file gets the right header" theBadHeaderFileDiffersOnlyInItsHeader             sed -i '' '1s/account_number/account_id/' $S/PAY-20261207.csv
rm -rf "$tmp"
git status --porcelain $S $API   # empty: every plant was undone
