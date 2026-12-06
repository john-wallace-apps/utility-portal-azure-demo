# NIS-12 counsel: Pragmatist (plan mode)

Material: the NIS-12 plan at 6ed533a, plus the Investigator's report (its corrections are treated as fact). 2026-12-05.

## My read

The plan is already close to the smallest version that demos the point. It is one screen with four things on it: a list, Confirm, Reject by code, and the auto-confirm switch. Everything stays in `apps/portal/`. It builds nothing another lane owns: NIS-17 (the Mock CIS ops endpoints) stays Services', and the ops landing stays NIS-13's. The NOT DOING list is honest, and each item has its "if we do nothing" line. Calendar: the card is labelled `sun` and blocks NIS-30 (prove it on Azure, Monday), so it fits Sunday as long as it does not slip into Monday's Azure day. I would not cut any of the four pieces. Without auto-confirm or Confirm, the move flow stalls at "waiting for confirmation" in the demo.

## Smallest version that is right, and the size

The scope is right as planned. Estimate: about 400 code lines. I expect **450-600**. Where it will grow:
- **The first `useMutation` in the portal** (Investigator: there is no existing pattern). The three mutations, their error mapping (409/404 to "already decided", anything else to fixed copy) and the cache invalidation will cost more than the 60 lines budgeted for queries.
- **The guard test.** The Investigator says the plan is stale here. Line 61 asserts that every ops route shows `/arrives with NIS-1[23]/`, and NIS-13 (ops payment-file runs) shares that regex. This is a rework of the test, not a swap of one string.
- **gen-api.** The four if/then pairs sit at `properties.data.allOf`, not at the top-level `allOf` (Investigator #6). It is still about 30 lines, provided the generator reads the correct path from the start.

This stays well inside L, and the re-plan trigger at about 800 lines is set correctly. Test lines do not count toward the band.

## Option A (canned text from the event schema): keep it

A costs about 30 generator lines plus one generated file. In return the portal holds no hand-kept text list, and the clerk sees exactly what the customer will see. That is John's "no free text from clerks" (NIS-5), shown on screen. B is smaller by about 30 lines, but it plants a hidden agreement with NIS-17 in a field the contract calls customer-facing. That costs more in review than the 30 lines it saves. I checked one smaller variant: a Vite JSON import of the schema at runtime instead of gen-api. It would avoid editing `gen-api.mjs`, which NIS-38 (portal auth hardening) also touches. But it needs an `fs.allow` change to read outside the app root, and it breaks the "generated at build" pattern. Not worth it.

## Trims and cautions (ranked, at most three)

1. **Do not rebuild the guard test. Make the smallest edit, and tell NIS-13 now.** Split line 61's check per route: the work-queue route asserts its heading, and the placeholder routes keep the regex. Keep the plan's new "a non-ops user sends no `/ops/` request" assertion: it is never-exempt #2 and cheap. Add "Service requests" to the "customer never sees ops nav" check (one line; the Investigator found it missing). Then send NIS-13's holder one line, so the two cards do not both rewrite line 61 and collide at merge. If we do nothing: two UI cards edit the same assertion in parallel, and the second one to land pays for a rebase and a review round.
2. **Drop the duplicated QueryPanel state tests.** NIS-11 and NIS-44 (refresh-failed notice) already prove QueryPanel's loading, error and refresh-failed states. For this page, test only the empty state, which carries its own copy, and one error render. Accept QueryPanel's "We couldn't load your work queue" wording. Do not add a variant to QueryPanel for ops copy. If we do nothing: about 3 redundant tests and a wording that reads a little odd to a clerk. It is cosmetic.
3. **Settings save: use the PUT's 200 body (`setQueryData`); do not add a refetch.** Decide this in the plan, so review does not decide it in round 2. If we do nothing: one extra GET per save. That is harmless, but undecided choices are where review loops start.

Never trim these (never-exempt #2 and the flagged write path): the role-gating proof by deletion, the no-`/ops/`-request check for customer and noRoles, and the AC #2 submit-disabled proof. The in-flight disable is one line and its test is cheap, so keep it. If we did nothing, the server's 409 would show "already decided". Nothing would be posted twice, so it is not ruinous, but it costs less to keep than to argue about.

## Slope verdict

Flat. It adds one generated reader (not a holder) and the first mutation pattern, which later ops cards (NIS-13) will reuse. That is investment, not drift. It adds no new UI pattern.

## Recommendation

Go as planned, with trims 1-3. Expect 450-600 code lines. Plan to merge Sunday, so that NIS-30 starts Monday morning.

## What would change my mind

- **A design question in review that is not on this list** (a different error-copy scheme, paging, a stateful dev mock): those are "while I was here". Push them to NOT DOING.
- **gen-api turning out to need more than reading the four pairs** (for example, reconciling them with the Java enum): stop. Fall back to the schema's `reasonText.enum`, read by index next to the yaml code enum (the order is already guarded by `OneHomeTest`), and file the rest as a gap.
- **Code past about 700 lines by Sunday midday:** cut the auto-confirm panel to the switch alone, with the delay read-only, before cutting any test.
