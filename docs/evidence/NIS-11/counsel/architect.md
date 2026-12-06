# NIS-11 counsel: Architect

Material: the NIS-11 plan at 3d89b66, the Investigator's report (corrections taken as fact: six heading waits, not five; production retries 4xx; `TIMELINE_STEP_TEXT` would be a second label set). Read: `contracts/account-api.openapi.yaml` (TimelineStep, Rejection, ServiceRequest, TooManyRequests), `format/display.ts`, `pages/shared/panels.tsx`, `main.tsx`, architecture §2 and §6, NIS-27 and NIS-44 on main.

## Read

**Seam: clean.** The page reads one ratified endpoint (NIS-4). The names, the step enum (which includes REJECTED), the 404-for-another-account rule, `rejection.reasonText` as customer-facing text and the 32-hex `correlationId` all match the contract. No contract change, and nothing written. Showing reasonText as received keeps the code-to-text list in one home (the event schema and `RejectReasonCode`). Right.

**Azure: survives, with one cross-lane fact to pass on.** The full trace id is the right call in Azure too: Application Insights' `operation_Id` is the same 32-hex W3C trace id, so the full id works in both Jaeger and App Insights, and the artboard's short form would work in neither. The open fact is the poll rate. NIS-27 (APIM: import, validate-jwt, rate limits) sets `rate-limit-by-key` per subject but has no number yet. A status page polls 20 times a minute per tab, on top of everything else the session calls. A limit below that breaks the demo's live moment in Azure only, which is where nobody tests until NIS-30. The plan handles a 429 acceptably (it is an error, polling stops, Try again), but the limit should be set knowing the rate. Today the 3 s figure lives only in this plan.

**Frame challenge: the plan writes a second copy of what QueryPanel and NIS-44 own. The frame does not hold here.** `panels.tsx` says QueryPanel "is the ONE place a data panel's loading, error and empty states are written". NIS-44 (portal query defaults: no retry on 4xx, keep shown data when a background refetch fails, UI lane, S, open) is the fix to exactly the two things this plan builds by hand:
- The plan's own loading skeleton, its error with Try again, and its "a failed poll keeps the timeline, adds a couldn't-refresh alert" are NIS-44's AC1, written a second time on one page. When NIS-44 lands, the portal has two behaviours for a failed refetch.
- The plan's "stops on an error" and its 404 notice rely on `state.error`. In production (bare `new QueryClient()`, Investigator #19), a 404 is retried three times, so the not-found notice appears after about 7 s. That is NIS-44's AC2.

The better shape: **take NIS-44 first** (same lane, same agent, S, about 40 lines; ordinal 25000 today, behind this card at 4000). Then NIS-11 renders through QueryPanel and adds only what is new: a not-found branch. That branch should be a small QueryPanel option (for example `notFound?: ReactNode`, shown when the error is an ApiError 404), not page-local, because NIS-12's ops screens will want it too. The page shrinks by roughly 30 lines and NIS-44 adds roughly 40, so the total barely moves, and there is one home. The alternative, folding NIS-44's two fixes into this card, would also work, but it mixes a portal-wide default into a page PR. Reordering is cleaner.

**Labels: one home, but avoid a parallel map.** `REQUEST_STATUS_TEXT` and the planned `TIMELINE_STEP_TEXT` key the same enum. Three of their entries are the same strings (Submitted, Sent to billing system, Rejected by billing system), and two differ on purpose: the artboard's "Address and dates checked" against "Checked", and "Confirmed" against "Confirmed by billing system". These are real context-specific copy, so two maps are defensible. Two independent literals for the same string are not. Derive the timeline map from the status map and override only the two that differ, and add a comment that names why they differ. Compose "· email sent" in timeline.ts from `notifyEmail`; don't store it as a label. One-off page prose ("Waiting for confirmation", "Not yet", "Quote this reference if you call us:") can stay in the page: it is said once and is not keyed by data.

## Smallest version that is right

The plan as written, plus: (1) NIS-44 lands first and the page uses QueryPanel, with a `notFound` option added there; (2) `TIMELINE_STEP_TEXT` derived from `REQUEST_STATUS_TEXT` with two overrides; (3) one line to the Platform lane for NIS-27: "the status page polls every 3 s (20/min per open tab); set the per-subject limit well above the session's total". Rough size: unchanged, at about 230 page-side lines plus NIS-44's S.

**Slope:** neutral to positive if (1) is taken: it removes the last placeholder and adds no holder. Without (1), it puts a second refetch-failure policy on the slope, which NIS-44 then has to find and undo.

## Recommendation (ranked)

1. Reorder: NIS-44 before NIS-11, and render through QueryPanel, with not-found added to QueryPanel. Cost: about 1 hour of sequencing, and the card waits on an S card in its own lane.
2. Derive the timeline labels from `REQUEST_STATUS_TEXT`. Cost: none.
3. Tell NIS-27 the poll rate. Cost: one note. If we do nothing, an Azure-only 429 could freeze the timeline during NIS-30 or the demo.

**What would change my mind:** if John wants NIS-11 on screen tonight, ahead of everything else in the UI queue. Then build it page-local, with a comment that points at NIS-44, and add to NIS-44's scope "move NIS-11's states into QueryPanel". That is deliberate debt with a named owner, not a silent second copy.
