#!/usr/bin/env bash
# NIS-43: plant one mismatch at a time, run the guarding test, expect a FAIL, restore. Run from the worktree root.
set -u
plant() { # file old new
  python3 -I -c 'import sys,pathlib;p=pathlib.Path(sys.argv[1]);s=p.read_text();assert s.count(sys.argv[2])==1,sys.argv[2];p.write_text(s.replace(sys.argv[2],sys.argv[3]))' "$@"; }
portal() { (cd apps/portal && npx vitest run src/format/quarantineReasons.test.ts src/pages/ops/PaymentRunsPage.test.tsx >/dev/null 2>&1); }
java()   { (cd services && ../tools/dev/mvn -q -pl payment-processor test -Dtest=PaymentRunServiceFileNameTest -Dsurefire.failIfNoSpecifiedTests=false >/dev/null 2>&1); }
check() { # label file old new runner
  bak=$(mktemp); cp "$2" "$bak"; plant "$2" "$3" "$4"
  if $5; then echo "NOT PROVEN  $1"; else echo "PROVEN      $1"; fi
  cp "$bak" "$2"; rm -f "$bak"; }
check "doc text changed, display.ts not"      docs/contracts/payment-file.md "| Duplicate payment ID |" "| Duplicate payment ID (already posted) |" portal
check "display.ts changed, doc not"           apps/portal/src/format/display.ts "'Duplicate payment ID'," "'Duplicate payment ID (already posted)'," portal
check "display.ts ANF text drifts"            apps/portal/src/format/display.ts "'Account ID is malformed or not in billing system'," "'Account not found in billing system'," portal
check "processor FILE_NAME drifts"            services/payment-processor/src/main/java/com/demoutility/payments/run/PaymentRunService.java '"^PAY-[0-9]{8}\\.csv$"' '"^PAY-[0-9]{8}\\.CSV$"' java
check "event schema pattern drifts"           contracts/events/payment.posted.v1.schema.json '"^PAY-[0-9]{8}\\.csv$"' '"^PAY-[0-9]{6,8}\\.csv$"' java
check "contract name rule drifts"             docs/contracts/payment-file.md 'must match `^PAY-[0-9]{8}\.csv$`' 'must match `^PAY-[0-9]{8}\.txt$`' java
check "contract name rule line removed"       docs/contracts/payment-file.md '- **The name rule.** The base name' '- The base name' java
git status --short
