import subprocess, sys, re, pathlib
WT = pathlib.Path('/Users/john/Desktop/Developer/AppsInc/Code/wt/NIS-37')
S = 'services/'
PP = S+'payment-processor/src/main/resources/db/migration/V2__api_checks.sql'
AC = S+'account-service/src/main/resources/db/migration/V2__api_checks.sql'
CI = S+'mock-cis/src/main/resources/db/migration/V2__api_checks.sql'
A1 = S+'account-service/src/main/resources/db/migration/V1__account_schema.sql'
C1 = S+'mock-cis/src/main/resources/db/migration/V1__cis_schema.sql'
ASEED = S+'account-service/src/main/resources/db/seed/R__seed.sql'
CSEED = S+'mock-cis/src/main/resources/db/seed/R__seed.sql'
API = 'contracts/account-api.openapi.yaml'
plants = [
 ('G1 started_at NOT NULL', PP, 'ALTER TABLE payment_run ALTER COLUMN started_at SET NOT NULL;', '', 'ConstraintsTest'),
 ('G2 status_reason check', PP, "AND status_reason IN ('BAD_HEADER')", '', 'ConstraintsTest'),
 ('G3 amount_posted widen', PP, 'ALTER TABLE payment_run ALTER COLUMN amount_posted TYPE numeric(18, 2);', '', 'ConstraintsTest'),
 ('G4 correlation_id check', AC, "ADD CONSTRAINT service_request_correlation_id CHECK (correlation_id ~ '^[0-9a-f]{32}$'),", '', 'ConstraintsTest'),
 ('G5 reject_reason_code check', AC, ",\n    -- The API's RejectReasonCode.\n    ADD CONSTRAINT service_request_reject_reason_code CHECK (\n        reject_reason_code IN ('ADDRESS_NOT_SERVICEABLE', 'DATE_UNAVAILABLE', 'ACCOUNT_ISSUE', 'OTHER'))", '', 'ConstraintsTest'),
 ('G6 activity file_name', AC, 'AND amount IS NOT NULL AND file_name IS NOT NULL)', 'AND amount IS NOT NULL)', 'ConstraintsTest'),
 ('G7 work_item reason_code', CI, "    -- The API's RejectReasonCode.\n    ADD CONSTRAINT work_item_reason_code CHECK (\n        reason_code IN ('ADDRESS_NOT_SERVICEABLE', 'DATE_UNAVAILABLE', 'ACCOUNT_ISSUE', 'OTHER')),\n", '', 'ConstraintsTest'),
 ('G8 work_item rejection', CI, "(status = 'REJECTED') = (reason_code IS NOT NULL) AND (reason_code IS NULL) = (reason_text IS NULL)", "true", 'ConstraintsTest'),
 ('G9 work_item order number', CI, "CHECK ((status = 'CONFIRMED') = (cis_order_number IS NOT NULL))", "CHECK (true)", 'ConstraintsTest'),
 ('G10 decided_by enum (V1, was masked)', C1, "decided_by  text CHECK (decided_by IN ('AUTO', 'CLERK')),", 'decided_by  text,', 'ConstraintsTest'),
 ('G11 rejection 2nd clause (V1, F6)', A1, "\n        AND (reject_reason_code IS NULL) = (reject_reason_text IS NULL)", '', 'ConstraintsTest'),
 ('G12 seed meterAccess (account)', ASEED, '          "meterAccess": {"phone": "(614) 555-0142", "notes": "Side gate, meter on the left"},\n', '', 'SeedTest'),
 ('G13 seed meterAccess (cis)', CSEED, '          "meterAccess": {"phone": "(614) 555-0142", "notes": "Side gate, meter on the left"},\n', '', 'SeedTest'),
 ('G14 column grant seen (plant a grant)', CI, "ADD CONSTRAINT work_item_order_number", "ADD CONSTRAINT work_item_order_number", 'GrantsTest', "\nGRANT SELECT (account_id) ON work_item TO account_svc;\n"),
 ('G15 enum drift (API gains a code)', API, "enum: [ADDRESS_NOT_SERVICEABLE, DATE_UNAVAILABLE, ACCOUNT_ISSUE, OTHER]", "enum: [ADDRESS_NOT_SERVICEABLE, DATE_UNAVAILABLE, ACCOUNT_ISSUE, OTHER, NO_ACCESS]", 'ConstraintsTest'),
]
only = sys.argv[1:] 
for pl in plants:
    name, f, old, new, cls = pl[:5]
    append = pl[5] if len(pl) > 5 else ''
    if only and name.split()[0] not in only: continue
    p = WT/f; orig = p.read_text()
    assert orig.count(old) == 1, (name, 'old text not unique/missing')
    p.write_text(orig.replace(old, new) + append)
    r = subprocess.run(['tools/dev/mvn','-B','-q','-f','services/pom.xml','-pl','db-schema-tests','-am','test',
                        f'-Dtest={cls}','-Dsurefire.failIfNoSpecifiedTests=false'], cwd=WT, capture_output=True, text=True)
    p.write_text(orig)
    out = r.stdout + r.stderr
    fails = [l.strip() for l in out.splitlines() if re.search(r'\[ERROR\]\s+\w+Test\.\w+', l) or 'Tests run:' in l and 'FAIL' in l]
    print(f'{name}: exit={r.returncode}', flush=True)
    for l in fails[:4]: print('   ', l[:230], flush=True)
st = subprocess.run(['git','status','--porcelain'], cwd=WT, capture_output=True, text=True).stdout
print('status after:', st)
