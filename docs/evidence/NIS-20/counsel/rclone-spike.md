# NIS-20 spike: rclone `serve sftp` over Azurite (the Architect's re-frame), 2026-12-05 21:38-21:42 ET

Throwaway network `nis20spike`: azurite:3.38.0 and rclone/rclone:1.69 (97 MB image),
`rclone serve sftp az:payments-inbox` with the azureblob backend pointed at Azurite (well-known dev
account). Client: macOS `sftp` driven by `/usr/bin/expect` (no sshpass on this Mac). All removed after.

| Test | Result |
|---|---|
| sftp put of PAY-20261204.csv (116,034 B) throttled to ~10 KB/s, listing the inbox every 2 s | No blob until the upload finished (t+8 s); then 116,034 B, whole. No partial blob while streaming. |
| sftp put aborted mid-upload (`kill -9` of the client at 6 s) | **A 32,768 B partial blob `PAY-20261205.csv` was committed under the final name.** rclone commits on close, and an abort closes. |
| put to `.PAY-20261206.csv.part`, then sftp `rename` to `PAY-20261206.csv` | Works: the final blob is 3,764 B, and the `.part` blob is gone (copy plus delete server-side). |

Conclusions:
- rclone removes the landing loop, the settle timer, the uid-1001/10001 permission problem and the
  symlink path (it serves no local filesystem), and sftp lands as an inbox blob, as Azure Blob SFTP does.
- It does NOT by itself close Risk R1 (a partial file under the final name). The `.part`-then-rename
  convention plus "the processor only takes names that match FILE_NAME" closes it. That holds equally
  for Azure Blob SFTP (NIS-29: filter Event Grid to `PAY-*.csv` subjects).
