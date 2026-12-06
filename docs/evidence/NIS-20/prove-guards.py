#!/usr/bin/env python3
"""NIS-20: prove each archive guard (class 3) by planting its removal and watching its NAMED test fail.

Run from the worktree root. Each plant edits one source file (from a backup, restored after), runs
the named test method alone, and is PROVEN only if the named method fails by assertion. Errors are INCONCLUSIVE.
"""
import os, pathlib, re, shutil, subprocess, sys

ROOT = pathlib.Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())
SRC = ROOT / "services/payment-processor/src/main/java/com/demoutility/payments"
PLANTS = [
    ("archive only on a final exit 0", SRC / "source/InboxRun.java",
     "        if (code != 0) {\n            return code;\n        }\n", "",
     "InboxRunTest", "aCisRefusalIsExitOneAndTheBlobStaysInTheInboxUnarchived"),
    ("the inbox delete is ETag-conditional", SRC / "source/BlobInbox.java",
     "new BlobRequestConditions().setIfMatch(fetched.etag()), null,", "null, null,",
     "InboxRunTest", "aBlobReplacedAfterItWasReadIsNotDeleted"),
    ("the watcher takes only FILE_NAME names (no .part upload)", SRC / "PaymentWatcher.java",
     "if (!PaymentRunService.FILE_NAME.matcher(name).matches()) {", "if (false) {",
     "PaymentWatcherTest", "theWatcherRunsOnlyPaymentFileNames_neverAPartUploadOrAnotherName"),
    ("the archive never overwrites", SRC / "source/BlobInbox.java",
     ".upload(BinaryData.fromBytes(fetched.file().bytes()), false);", ".upload(BinaryData.fromBytes(fetched.file().bytes()), true);",
     "InboxRunTest", "anArchiveNeverOverwritesAnEarlierArchiveCopy"),
]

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
