# NIS-43 counsel: Investigator

2026-12-06 11:47 ET. Plan v1 read at f81ea15. Claims checked against the worktree wt/NIS-43 at 362b972 (main) and against origin/main's board.
Paths are under `services/payment-processor/src/main/java/com/demoutility/payments/` unless they start at the repo root.

## Claims

| # | Claim (plan v1) | Verdict | Evidence |
|---|---|---|---|
| 1 | The business date is the run's started_at in America/New_York and is the same on every pass | CONFIRMED | `file/PaymentFileParser.java:40-43` `businessDate(startedAt)`; `run/PaymentRunService.java:94-95` passes `run.startedAt()`, read from `payment_run` (`:124`). Test: `PaymentRunTest.java:189` `aResumeAfterMidnightKeepsTheRunsBusinessDate` |
| 2 | Rows already quarantined in the run are final and never resent | CONFIRMED | `PaymentRunService.java:132-139` skips the row numbers already in `quarantined_row`. Test: `PaymentRunTest.java:208` |
| 3 | An in-file repeat is DUPLICATE_PAYMENT_ID whatever the CIS answered for the first copy | CONFIRMED | `PaymentFileParser.java:55-64`: decided in stage 1, before anything is sent; the detail is `"Repeats row " + first` |
| 4 | `detail` says "Repeats row N" or "Already posted …" | CONFIRMED | `PaymentFileParser.java:63`; `PaymentRunService.java:215-221` |
| 5 | The file-name rule is `^PAY-[0-9]{8}\.csv$`, as in the payment.posted.v1 schema; the length is fixed at 16 | CONFIRMED | `PaymentRunService.java:57`; `contracts/events/payment.posted.v1.schema.json:21` has the same pattern; 4+8+4 = 16 characters |
| 6 | A bad name is refused before a run row exists, with exit 1 | CONFIRMED | `PaymentRunService.java:77-81` returns before `findOrStart`; `run/RunResult.java:14` `BAD_FILE_NAME(1)`. Test: `PaymentRunTest.java:180` |
| 7 | For a refused name, "Nothing is read" | WRONG (job paths) | In both job paths the bytes are read BEFORE the name check: `run/PaymentPass.java:41` calls `reader.read()`, which is `source/LocalFileSource.java:12-14` `Files.readAllBytes` (local) or `source/BlobInbox.java:94-101` `fetch` (blob, `source/InboxRun.java:35-37`). Nothing is parsed, posted or quarantined. Only the watcher never fetches the file (claim 9) |
| 8 | The name is not logged, only its length | CONFIRMED for the processor; UNCHECKABLE beyond it | `PaymentRunService.java:79` logs only the length; `InboxRun.java:56-60` `loggable`; `BlobInbox.java:106` uses `loggable`; `PaymentPass.java:54` logs no name. The Azure trigger is NIS-29's Logic App and is not built yet, so what it logs cannot be checked today (Deploy could check it once NIS-29 is built) |
| 9 | The local watcher never picks up such a file | CONFIRMED | `PaymentWatcher.java:61-62` `continue` before `inboxRun.process` |
| 10 | The digits are not checked as a date | CONFIRMED | Pattern only (`[0-9]{8}`); no date parse on the name anywhere in `PaymentRunService` |
| 11 | The CIS 422s a whole batch on a bad fileName (1-255 printable characters); the pattern is stricter | CONFIRMED in code, not in the contract | `services/mock-cis/.../payments/PaymentBatch.java:25` `^[^\p{Cntrl}]{1,255}$`. `contracts/cis-internal.openapi.yaml:229` says only `fileName: { type: string }`. NIS-41 (Later: CIS contract wording) carries "fileName 1-255 printable characters" |
| 12 | ACCOUNT_NOT_FOUND has two causes: stage-1 rule 5 (bad pattern) and the CIS's answer | CONFIRMED | `PaymentFileParser.java:92-94`; `PaymentRunService.java:170`. The CIS answers it for "no such account" (`cis-internal.openapi.yaml:155`; FK, `PaymentBatchService.java:33`) |
| 13 | The processor and the database hold codes only; reason_text was dropped by NIS-37 | CONFIRMED | `file/PaymentReason.java` (codes only; its comment says "never here (NIS-37)"); `payment-processor/.../V2__api_checks.sql:22` `DROP COLUMN reason_text` |
| 14 | The texts' only other holders are display.ts and PaymentRunsPage.test.tsx:52-53 | CONFIRMED (exact strings) | `git grep` outside backlog/: `apps/portal/src/format/display.ts:205-206`, `PaymentRunsPage.test.tsx:52-53`, plus historical `docs/evidence/` files and a SQL comment (`V1__payment_ops_schema.sql:43`, "already posted Dec 3") |
| 15 | quarantineReasons.test.ts parses the doc and fails if the doc and the map differ | CONFIRMED | `apps/portal/src/format/quarantineReasons.test.ts:11-28` (regex `^\| QUARANTINED \| \`(…)\` \| (.+?) \|$`, `toEqual`). `PaymentReasonContractTest.java` checks the codes only, not the texts |
| 16 | The design mock is at "docs/design" | WRONG | That path does not exist (`git ls-files \| grep -i design` returns nothing). The design is the claude.ai artifact named in `docs/implementation-handoff.md:17-18`, private to John |
| 17 | `services/payment-processor/README.md:26` is Services' | WRONG | `docs/process/lanes.md:12` gives `services/payment-processor/` to **Data**. Line 26 does say "Re-run with the **same bytes**" for every exit 1, including a bad name |
| 18 | `README.md:124` and processor `README.md:32` describe the rules | CONFIRMED | `README.md:124` "It refuses a name that is not `PAY-YYYYMMDD.csv`"; processor README `:32` states the business date |
| 19 | The ratified contract says a change "is its own card, with the same restatement" | CONFIRMED | `docs/contracts/payment-file.md:3-6`. The last change to the file is 1ddd49f (NIS-7) |
| 20 | Editing apps/portal needs UI's agreement on the card | CONFIRMED | `lanes.md:10` (UI owns `apps/portal/`), `:18` ("edited only through a seam card or with that lane's agreement on the card") |
| 21 | The NIS-37 journal header says 01:47; the work started at 10:06 (d8ae31f) | CONFIRMED | `docs/journal.md:378` `## 2026-12-06 01:47 ET · NIS-37 …`; `git show d8ae31f` is dated `2026-12-06 10:06:47 -0500`, "NIS-37: board – In Progress" |
| 22 | The forest tool is not adopted | CONFIRMED, with a note | `dev-practices.json:111` notes: "forest and review-card are not adopted yet". A `forest` config block exists, though (`:71-78`) |
| 23 | John's word: "3. yes" to the gated change | CONFIRMED (as recorded) | Card note 2026-12-06 00:08 (Data, nisource-interview-ad). His own message is not in the repo |

## What the plan leaves out (facts)

- **A shared-file rule.** `lanes.md:18-19`: "Shared files (`README.md`, `docs/journal.md`, `docs/knowledge-base.md`) are appended to, never rewritten." The plan's 01:47 to 10:06 fix edits an existing journal line. It is owed from NIS-37's review (F4, card note 11:34).
- **A stale comment in the guard test.** `quarantineReasons.test.ts:7-8` says "Three places hold the six texts (payment-file.md, PaymentReason.java, this map)". Since NIS-37, PaymentReason.java holds none.
- **display.ts's comment** (`:201-203`) quotes the contract: "the portal maps them to its texts". Nothing in the plan changes it.
- **The test row regex** ends `(.+?) \|$`. Any new text containing ` |`, or a table row reformatted, breaks both parsers: `quarantineReasons.test.ts` checks the count (6), and `PaymentReasonContractTest` checks the order.
- **The Azure entry for a bad name.** NIS-29 (status column "Data"; Logic App and Event Grid start the job) filters subjects to `/blobs/PAY-…` ending `.csv` (card line 42). So only names that pass that filter but fail the pattern reach the job and exit 1. NIS-53 (Later, `@data`: the watcher stops retrying files that can never finish) lists "a misnamed blob … never shown to the clerk".
- **The paid_on column wording.** Two places use the phrase: the `paid_on` row ("not after today's business date … at processing") and stage-1 rule 3 ("is in the future"). The plan covers both.
- **The other holders of the business zone.** NIS-56 (Services column: move the America/New_York copies to one constant) names display.ts and the processor's two copies (`PaymentFileParser.java:29`, `PaymentRunService.java:58`).
- **Open cards on the same files (origin/main board):** NIS-41 (Later; CIS contract wording) mentions payment-file.md as the home of the 1900 bound; NIS-56 (Services) touches display.ts. No other open card names payment-file.md, display.ts or PaymentRunsPage. The forest tool is not adopted, so this was checked by `git grep` over `backlog/tasks`.
- **The account-api examples** (`contracts/account-api.openapi.yaml`) hold no reason text, so they need no change.
