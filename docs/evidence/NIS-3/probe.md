# NIS-3 throwaway probe: PR #4 (closed unmerged, 2026-12-05)

Fake code only: the planted controller and test never merged. Their refs stay public on GitHub.

| Proof | Commit on PR #4 | Run / alert | Observed |
|---|---|---|---|
| Guard (1), `security-events: write`. On a `pull_request` run it cannot be proven: GitHub accepts the upload without the permission. | a6aeca4 (permission removed) | pull_request CodeQL run 47498357282 | "Successfully uploaded results", conclusion success |
| Guard (1), on a push run (probe branch added to `push:`) | e8c3d33 (permission still removed) | push CodeQL run 47498512261 | `##[error]Resource not accessible by integration` at "Uploading results"; conclusion failure |
| Guard (1), restored | f445674 | push CodeQL run 47498895153 | success |
| AC #5: planted SQL concatenation, Java, `build-mode: none` | f445674 / 11d6548 | code-scanning alert #1 | `java/sql-injection`, severity high, `ProbeController.java:19` |
| Guard (3): a failing test turns CI red | 0da0960 | CI run 47499074547 | `services` failure: `ProbeFailingTest ... NIS-3 probe: this failure is deliberate`; portal and tools success |

Consequence: `security-events: write` matters for push and schedule runs, which upload main's baseline.
PR runs upload without it.
