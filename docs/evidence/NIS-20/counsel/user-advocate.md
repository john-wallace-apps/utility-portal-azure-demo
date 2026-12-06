# NIS-20 counsel: User advocate (Plan v1 at 6f1d56f)

2026-12-05, read-only. Seat: the customer, the ops clerk, the demo audience.

## Read

**This is the next thing.** The Sunday milestone (handoff §4, PRD milestones table) is "a payment file from drop to posted" locally. NIS-19 is Done, and NIS-13 (the ops screen for payment runs and quarantined rows) is In Progress in UI. Without NIS-20, that screen has nothing to show unless someone types a `docker compose run`. John's only words are "1. yes" to taking NIS-20. Nothing on the card narrows the scope. The re-rating to counsel and FLAGGED is right, and nothing in the plan is a feature nobody will see: the job half is Monday's read path.

What the plan misses is the person standing at the keyboard. It is built for the pipeline, not for the drop shown on stage:

1. **The SFTP landing loops forever as planned (must fix before code).** The Investigator found (fact 10) that the watcher runs as uid 10001 and cannot delete files in the sftp inbox, which belongs to uid 1001 and is mode 755. So the delete after upload fails and the file stays in landing. Once the first run is archived, the inbox name is free again, the file is uploaded again, it comes back DUPLICATE_RUN, and it is archived again, every 10 seconds. If the demo opens `payments-archive`, it shows a growing pile of copies. Risk and the Architect own how to fix it. For me the AC "processed without manual steps" fails until it is fixed.
2. **The stage drop stalls on prompts.** `drop-file.sh` "does an sftp put". This Mac has no `sshpass`, and its `curl` has no sftp support (checked: `curl -V`). So the bare `sftp` prompts for the password. Worse, atmoz/sftp makes a new host key each time the container is recreated, so the second demo run prints "REMOTE HOST IDENTIFICATION HAS CHANGED" on screen. The script should run without any prompt: `/usr/bin/expect`, which is present, fed `SFTP_PASSWORD` from `.env`; plus `-o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null`, for localhost only.
3. **The presenter gets no feedback, and the room gets dead air.** In the worst case, the 3 s settle plus the 10 s poll means about 13 s of silence after the put, and then nothing in the terminal says what happened. Set `PAYMENT_WATCH_INTERVAL=2s` in compose; listing Azurite costs nothing. Have `drop-file.sh` wait, with a timeout of about 60 s, for the watcher's log line for that file. It then prints one line: run id, outcome (FINISHED / DUPLICATE_RUN / left in inbox, exit 1) and the archive path. About 15 lines of shell.
4. **Rehearsals use up the demo.** There are three samples (`local/sample-files/PAY-20261204/06/07.csv`). Re-dropping a finished name is DUPLICATE_RUN: exit 0, archived, nothing new on the ops screen. That is ratified in payment-file.md, so the rule stays. But Wednesday's demo after a rehearsal would show nothing happening. The README section needs a "reset the payment demo" line, and the plan should name what it resets (the payment tables or the volume). The outcome line from item 3 also shows the presenter "already processed" instead of silence.
5. **A file with a wrong name disappears from the clerk's view.** BAD_FILE_NAME makes no run row (PaymentRunService:77-80). So the ops screen never shows it, the file sits in the inbox, and it is retried every poll. NOT DOING's claim that "the run row is the record" is false for this case. The cheapest guard for the demo: `drop-file.sh` checks `PAY-YYYYMMDD.csv` before the put and refuses with a plain sentence. Make the real fix a gap card for NIS-19/contract: a wrong name should be refused and moved aside, not retried, which also matters for NIS-25's "retry on 1" in Azure. *If we do nothing:* a wrong drop on stage looks like a hang.

## Smallest version that is right

Plan v1 as written, plus: the landing-delete fix (item 1); `drop-file.sh` that never prompts, checks the name and prints the outcome (items 2, 3, 5); a 2 s poll in compose; and a README reset line (item 4). About 30-40 more lines, mostly shell. That stays inside M and well under the 600-line re-plan trigger.

## Slope

Flat. Items 2-5 sit in one script and one README section, the places the demo already touches. No new mechanism. They make the existing one usable on stage.

## Recommendation (ranked)

1. Fix the landing delete before building. Without it, AC #1 fails and the archive fills with copies.
2. `drop-file.sh`: no prompts, a name check, a one-line outcome with a timeout. Compose: poll every 2 s.
3. A README "reset the payment demo" line, and a gap card for BAD_FILE_NAME being retried and invisible.

## What would change my mind

- If NIS-31's demo script shows the drop only in Azure (Event Grid → Logic App), items 2-3 matter less locally. But rehearsals still run locally, so I would keep item 2.
- If the Pragmatist shows item 3 pushes the card past its band, drop the outcome line and keep only the faster poll and the no-prompt drop.
