# NIS-33 counsel: Pragmatist (plan mode, 2026-12-05)

Card: NIS-33 (dev Service Bus Basic namespace with the `email-outbound` queue, for local runs). Plan at 34e8bb1.
Investigator's corrections are taken as fact (claims 6, 11, 12 and the NIS-17 gap are used below).

## Read

The core is right and small: one Bicep module, one `up | env | down` script, README. It is the shortest path to
unblocking NIS-18 (Notification Worker) Sunday, and it is real Azure (goal one). Three parts carry growth the plan
does not price. All three are about proving things, not the module.

1. **The live check has no tool.** `az` has no data-plane send or receive for Service Bus. "Send with `send`, receive
   with `listen`, abandon 5 times to the DLQ" needs an SDK script, a REST client with a hand-made SAS token, or
   clicks in the portal's Service Bus Explorer. None is in the plan or the size. My guess is it adds 30-60 lines, plus
   a dependency, and is the likeliest thing to blow the band. The abandon-5 path also tests Azure's behaviour, which
   NIS-18 AC #4 already covers with its integration test against this namespace ("skipped when no connection string
   is set").
2. **The CI guard assumes ubuntu.** The existing `tools/dev/test-*.sh` run in the required `tools` job on
   **macos-latest** (Investigator 11). Building to ARM JSON needs `az` plus a Bicep download on the runner. Adding a
   new job means a ruleset change, which is gated. Adding a step to the existing job is not gated, but it takes on an
   `az` install inside a required check.
3. **Size band.** Module ~50, param ~10, script ~60-80, guard test ~40, plus the live-check tool. That comes to
   ~160-240 code lines, which is M (101-300, card-plan.md:75), not S. The re-plan trigger at ~200 would fire on plan as
   written.

## Smallest version that is right (about 120-150 code lines, band M, trigger at 250)

- Module as planned (Basic, the queue with max delivery 5 and DLQ on expiry, queue-scoped `send` and `listen`,
  outputs give names only). Keep the `sku` param, since it costs nothing. **Drop the `sasPolicies` switch** until
  NIS-25 needs it. If we do nothing: NIS-25 adds one bool and a condition, ~5 lines, and tests it against the case it
  serves.
- Script `up | env | down` as planned (never echoes a key, mode 600, rerunnable).
- **Guard test as a plain grep, no `az` in CI**, added as one step in the existing `tools` job:
  - (a) no `listKeys` in the `.bicep` source;
  - (b) the only `authorizationRules` are queue children with `Send` or `Listen`;
  - (c) maxDeliveryCount 5 and DLQ on;
  - (d) `git ls-files` has no `SharedAccessKey=` and no `RootManageSharedAccessKey`.
  This is the never-exempt guard, so prove each check by deleting it and watching the test fail. Run
  `az bicep build` once locally and save it as evidence. A grep is weaker than reading the compiled ARM, but this is a
  single 50-line module.
- **Live check, cut down:**
  - `az servicebus queue show` reads back maxDeliveryCount, the DLQ setting and the TTL;
  - `az servicebus queue authorization-rule list` shows the rights (Send only, Listen only, no namespace rule);
  - one send and receive through Service Bus Explorer in the portal (zero code, a screenshot with keys out of frame).
  **Defer the abandon-5 to DLQ check to NIS-18's integration test.** If we do nothing: a wrong delivery count is
  still caught by `queue show` today, and the DLQ behaviour is proven by NIS-18 on Sunday against the same namespace.

## Not building here (each a note on another card, not code)

- **DLQ count reader for NIS-17 (Mock CIS)'s `/ops/dead-letters/summary`** (Investigator gap). A third policy or RBAC
  is NIS-17's decision. Put a one-line note on NIS-17. If we do nothing: the email count is missing or shows 0 locally
  until NIS-17 picks how it reads it.
- **NIS-25 reuse is unrecorded** (Investigator 6). Put a one-line note on NIS-25 ("reuse `infra/modules/servicebus.bicep`").
  If we do nothing: NIS-25 may write a second module, which means a third holder of the queue properties.
- **Basic quota and throughput for 1,842 commands** (NIS-18 note) is NIS-18's to decide.

## Calendar

This is a Saturday card, and NIS-18 needs it Sunday. It fits tonight if the live check is the cut-down version above.
Hard prerequisites before anything: `brew install azure-cli`, John runs `! az login`, and John gives his word for the
first `up`. Ask for all three in one message, so the card does not stall twice.

## Slope

Flat. One new home (`infra/`), and it removes the emulator from the local path. The one patch is the second holder of
the queue properties, already recorded as debt. A senior racing to Tuesday builds this now, minus the switch and the
abandon loop.

## Recommendation (ranked)

1. Cut the live check to `queue show` + `authorization-rule list` + one portal send and receive. Leave abandon-5 to
   NIS-18.
2. Make the guard test grep-based in the existing macOS `tools` job, with no `az` in CI. Run the ARM build once
   locally as evidence.
3. Re-band to M (~120-150 lines, trigger at 250). Drop `sasPolicies` until NIS-25.

## What would change my mind

- `az` and Bicep are preinstalled on macos-latest and run in under a minute: then build the ARM JSON in CI as planned.
- NIS-18 drops its integration test: then keep the abandon-5 check here, written as a small script.
- The Risk or Security seat shows a source grep can miss a key output the ARM build would catch, in a module this
  size: then build the ARM in CI.
