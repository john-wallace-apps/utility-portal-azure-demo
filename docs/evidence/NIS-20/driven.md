# NIS-20 driven on the real stack (2026-12-05, 22:05–22:29 ET)

The Data lane's own project and ports (upd-data, `tools/dev/lane-stack.sh env data` with
COMPOSE_PROFILES=all), only the pipeline's services:
`docker compose -p upd-data … up -d --build --wait postgres kafka keycloak mock-cis azurite sftp payment-watcher`.
Drops go through `tools/dev/drop-file.sh --stack data <file>` under `/bin/bash` (macOS bash 3.2).

| What | Observed |
|---|---|
| Watcher start | `blob storage: auth=connection-string inbox=payments-inbox archive=payments-archive`, then `watcher: polling every PT2S` |
| Drop PAY-20261204.csv (already finished on this database by NIS-19's drive) | `ARCHIVED PAY-20261204.csv`; the watcher logs `result=DUPLICATE_RUN … exit=0`. The inbox is empty and the archive holds `20261206T030950Z/PAY-20261204.csv` (116,034 B) |
| Drop PAY-20261203/02/01.csv (fresh names) | `ARCHIVED` each; the run rows are written |
| Refusals | `notes.txt` gives "no such file". `/etc/hosts` and `bad-name.csv` give "refused: … PAY-YYYYMMDD.csv". Exit 1 each, nothing put |
| Wrong SFTP_PASSWORD | `drop-file: the sftp put failed`, exit 1 |
| **Aborted upload** (client `kill -9` mid-put to `.PAY-20261130.csv.part`) | The inbox holds `32768 .PAY-20261130.csv.part`: **no watcher line, no run row**. The partial file is never read (class 3) |
| **CIS down** (`docker stop upd-data-mock-cis-1`), drop PAY-20261205.csv | `LEFT IN INBOX PAY-20261205.csv (exit=1)`; the run is RUNNING; 4 × `outcome=LEFT_IN_INBOX` while down |
| CIS back (`docker start`) | `watcher: file=PAY-20261205.csv exit=0 outcome=ARCHIVED`; the run is NEEDS_REVIEW 1845 total, 0 posted, 1845 quarantined (every payment id already posted by PAY-20261204's run: each row has an outcome) |
| sftp healthcheck noise | `nc -z` probes log `SSH login failed` at ERROR. After start_interval 2s / interval 5m: 0 such lines in 20 s |

Found while driving, and fixed:
- **expect one-line blocks**: `expect { "sftp>" {} timeout { exit 1 } }` on ONE line is read as a single
  literal pattern, so each step waited out its 60 s timeout and its failure branches never ran. They are
  now multi-line blocks (a `step` proc). A drop went from 2 min 29 s to about 49 s.
- The remaining ~49 s is this machine's Docker Desktop port forwarding: the SSH banner is instant inside the
  network (`nc sftp 2022` from azurite: 0 s) but takes 3.8 s from the host. Every forwarded port showed a
  5–7 s first byte at the time (Keycloak 7.0 s, Mock CIS 5.5 s, Azurite 5.1 s), under other lanes' load.
