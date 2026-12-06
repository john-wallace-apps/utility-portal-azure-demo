# NIS-13 counsel: Compliance and security

Plan at 348efea, read 2026-12-05 ~21:50 ET against wt/NIS-13 and the Investigator's report (its corrections taken as fact).

## Read

The plan is sound on my axis. It is a read-only ops screen with no new auth code, secret, endpoint or infrastructure. What protects it is already in place, and I checked each piece:
- **Class 2 (ops screen).** The route stays in the `ops` section of `routing/routes.tsx`. The parent `RequireAccess access="ops-admin"` guards the whole section, so the page and its three queries never mount for anyone else. The real control is the server's 403 (`x-required-role: ops-admin` on all three operations, openapi :552, :584, :616, enforced by NIS-17 and APIM). The UI guard is the second layer. The plan's pinned literal-path test, plus proof by moving the route, is the right test, and it copies the NIS-12 pattern.
- **Class 4 (bank-file data).** The file has no name, address or email column (payment-file.md header: `payment_id,account_id,amount,paid_on,method`). `QuarantinedRow` exposes only rowNumber, accountId, amountRaw, reasonCode and detail, and detail is "ids and dates, never names". The client logs nothing (`api/client.ts` header), and QueryPanel shows fixed error copy, never `error.message` or the body. Sign-out calls `queryClient.clear()` (`auth/useSession.ts:69`), so cached ops rows do not outlive the session.
- **Secrets / exposure.** None added. MSW loads only under `import.meta.env.DEV && VITE_API_MOCKS` (`main.tsx:31`), so the fixtures never ship in a production build.
- **The ids are not authorization inputs.** The quarantine `runId` comes from the runs response, not the URL. Ops-admin may read every run, so this card has no IDOR surface.

## Smallest right version (a few lines on top of the plan's ~200)

Ranked:
1. **The pinned /ops/payment-files test carries its own positive control** (an ops-admin gets the page, and the recorder sees `/api/ops/payment-runs`), as the work-queue pin does at guard.test.tsx:112. The Investigator notes the 50 ms `settle()` "can pass vacuously" (NIS-49). The control is what makes "no ops request" mean something until NIS-49 replaces settle. About 6 lines.
2. **Treat file content as hostile text.** accountId, amountRaw and fileName come from whoever can drop a file on the SFTP/blob path. Render them as React text children only: never `dangerouslySetInnerHTML` (none exists in the portal today), never as an `href`, never through `formatMoney` or any parser (amountRaw `12O.50` must show as `12O.50`). Show null accountId and amountRaw as an em dash. Build the quarantine path with `encodeURIComponent(runId)`, as `useDecision` does. Add one test: a row whose amountRaw is `<b>1</b>` renders literally. Cost: a handful of lines. If we do nothing: React escapes text today, so the risk is a future refactor, not this code. That is why this is a test, not a rule.
3. **Live ops landing check, evidence hygiene** (carried from NIS-9 counsel): app-viewport screenshots and a written note. No HAR, trace, devtools or network capture, because they hold the bearer token. Name Avery Patel as the demo user, never her Keycloak password. Sign in only against the local Keycloak realm, so no token or credential goes into the journal, the card or the PR.

## Slope

Flat, and one item shrinks: after this card no ops route uses PlaceholderPage, and the guard test stops depending on placeholder text. Nothing here adds an auth mechanism, and none should be added. The per-route heading in the table test replaces "any h1", so it tightens the test without adding a new rule.

## Recommendation

Proceed as planned, with items 1 and 2 folded into the plan's Tests and "For the implementer". No never-exempt finding goes to John. The card's "Risk flag: unflagged" stands for the page. The guard-test changes are flagged, and the plan already treats them that way, with the proof by deletion.

## What would change my mind

- If the page took a runId from the URL (a selectable or deep-linkable run), I would want a test that a malformed id gets QueryPanel's 404 sentence and nothing else.
- If Download were built rather than snackbarred, CSV formula injection from file fields would need handling.
- If NIS-17's read endpoints let a customer token through, this UI guard would be the only layer left. NIS-17's AC #1 owns that, not this card.
