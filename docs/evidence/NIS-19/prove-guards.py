#!/usr/bin/env python3
"""NIS-19: prove each class-3/1/4 guard by planting its removal and watching its NAMED test fail.

Run from the worktree root. Each plant edits one source file (from a backup, restored after), runs
the named test method alone, and is PROVEN only if the named method fails by assertion. Errors are INCONCLUSIVE.
"""
import os, pathlib, re, shutil, subprocess, sys

ROOT = pathlib.Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())
SRC = ROOT / "services/payment-processor/src/main/java/com/demoutility/payments"
RUN = SRC / "run/PaymentRunService.java"
PLANTS = [
    ("same-run DUPLICATE counts as POSTED", RUN,
     "            if (sameRun(res, runId)) {", "            if (false) {",
     "PaymentRunTest", "aLostResponseIsResentAndCountedPostedOnce"),
    ("run ids compared as UUIDs, not strings", RUN,
     "return UUID.fromString(res.original().runId()).equals(runId);",
     "return res.original().runId().equals(runId.toString());",
     "PaymentRunTest", "aLostResponseIsResentAndCountedPostedOnce"),
    ("outbox insert ON CONFLICT (id) DO NOTHING", SRC / "outbox/PaymentEvents.java",
     "INSERT INTO outbox (id, topic, key, payload) VALUES (?, ?, ?, ?::jsonb)\n                    ON CONFLICT (id) DO NOTHING",
     "INSERT INTO outbox (id, topic, key, payload) VALUES (?, ?, ?, ?::jsonb)",
     "PaymentRunTest", "twoInstancesAtOnceStillPostEachPaymentOnce"),
    ("rows already quarantined are final on resume", RUN,
     "                continue; // already has its outcome", "                // continue; // already has its outcome",
     "PaymentRunTest", "rowsAlreadyQuarantinedAreFinalOnResume"),
    ("business date pinned to the run's start", RUN,
     "PaymentFileParser.businessDate(run.startedAt())", "PaymentFileParser.businessDate(clock.instant())",
     "PaymentRunTest", "aResumeAfterMidnightKeepsTheRunsBusinessDate"),
    ("run id hashes the file's bytes", SRC / "run/RunIds.java",
     '"payment-run:" + fileName + ":" + HexFormat.of().formatHex(sha256(bytes))', '"payment-run:" + fileName',
     "PaymentRunTest", "aChangedFileUnderARunningRunsNameIsRefused"),
    ("a 4xx leaves the run RUNNING (never quarantines the chunk)", SRC / "cis/CisPaymentsClient.java",
     "            } catch (RestClientResponseException e) {",
     "            } catch (RestClientResponseException e) {\n                if (e.getStatusCode().value() == 422) { return java.util.Map.of(); }",
     "PaymentRunTest", "a422LeavesTheRunRunningAndQuarantinesNothingFromTheChunk"),
    ("the header check rejects the whole file", SRC / "file/PaymentFileParser.java",
     "if (lines.isEmpty() || !HEADER.equals(stripBom(lines.get(0)))) {", "if (lines.isEmpty()) {",
     "PaymentRunTest", "aBadHeaderRejectsTheWholeFileAndPostsNothing"),
    ("in-file repeats compare with the first row SENT", SRC / "file/PaymentFileParser.java",
     "            if (row.valid()) {\n                Integer first", "            if (true) {\n                Integer first",
     "PaymentFileParserTest", "inFileRepeatsCompareOnlyWithTheFirstRowSent"),
    ("the file-name check refuses before a run exists", RUN,
     "if (!FILE_NAME.matcher(file.name()).matches()) {", "if (false) {",
     "PaymentRunTest", "aBadFileNameIsRefusedBeforeARunExists"),
    ("logs never carry the token (class 1)", SRC / "cis/CisPaymentsClient.java",
     "        this.http = http;",
     '        this.http = http.mutate().requestInterceptor((q, b, x) -> { var r = x.execute(q, b); log.info("headers {}", q.getHeaders()); return r; }).build();',
     "RelayAndLogsTest", "logsNeverCarryTheSecretTheTokenOrARawRow"),
    ("dates go to the CIS as ISO strings (review F2)", SRC / "cis/CisPaymentsClient.java",
     ".disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)", "",
     "PaymentRunTest", "theDemoFilePosts1842AndQuarantinesThree"),
    ("a NUL byte is replaced before the quarantine insert (review F6)", RUN,
     "return s == null ? null : s.replace('\\u0000', '\\uFFFD');", "return s;",
     "PaymentRunTest", "aNulByteInARowIsQuarantinedAndTheRunFinishes"),
]
LOGGED = '\n    private static String logged(String h) { log.info("auth {}", h); return h; }\n}\n'

def run(cls, method):
    return subprocess.run(["../tools/dev/mvn", "-B", "-q", "-ntp", "-pl", "payment-processor", "test", f"-Dtest={cls}#{method}"],
                          cwd=ROOT / "services", capture_output=True, text=True).stdout

import os
ONLY = [x for x in os.environ.get("ONLY", "").split("|") if x]   # re-run some plants by name
failed = 0
for name, path, old, new, cls, method in PLANTS:
    if ONLY and name not in ONLY:
        continue
    text = path.read_text()
    if old not in text:
        print(f"NOT APPLIED  {name}: the guard's text is not in {path.name}"); failed += 1; continue
    backup = path.with_suffix(".bak")
    shutil.copy(path, backup)
    try:
        planted = text.replace(old, new, 1)
        path.write_text(planted)
        out = run(cls, method)
        if re.search(r"Tests run:.*Errors: [1-9]", out):
            # An exception IN the named method: name it, so a reader can tell the guard's absence (e.g. a
            # duplicate-key or CHECK violation) from a broken setup (container start, wiring).
            m = re.search(rf"{cls}\.{method}.*?\n.*?([A-Za-z.]+(?:Exception|Error)[^\n]{{0,160}})", out, re.S)
            cause = m.group(1) if m else "unknown"
            setup = re.search(r"ContainerLaunch|Could not prepare|ApplicationContext|Connection refused", cause)
            if setup:
                print(f"INCONCLUSIVE {name} (setup error: {cause})"); failed += 1
            else:
                print(f"PROVEN       {name}  ({cls}.{method} throws: {cause})")
        elif re.search(rf"\[ERROR\]   {cls}\.{method}[:(]", out):
            print(f"PROVEN       {name}  ({cls}.{method} fails)")
        else:
            print(f"NOT CAUGHT   {name} (expected {cls}.{method} to fail)"); failed += 1
    finally:
        shutil.move(backup, path)
        os.utime(path)  # newer than the planted .class, so the next build recompiles (review F3)
print("git status:", subprocess.run(["git", "status", "--porcelain", "services"], cwd=ROOT, capture_output=True, text=True).stdout.strip() or "clean")
sys.exit(1 if failed else 0)
