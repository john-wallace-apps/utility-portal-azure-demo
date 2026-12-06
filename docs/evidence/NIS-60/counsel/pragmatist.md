# NIS-60 counsel: Pragmatist

Plan read at dfb30c4, with the Investigator's corrections taken as fact. Written 2026-12-06 (Sunday).

## Read

The plan is the right size, in the right lane, using the right option. Option B (one callback class
plus azure-identity, switched on by env) is the smallest version that meets the card. Option A would
bring the Spring Cloud Azure BOM and the Netty problem from NIS-52 back. Option C would hide
behaviour. The card is due Monday noon and blocks NIS-30 (the Azure end to end). Building it Sunday
afternoon, ahead of NIS-18 (notification-worker), is what John asked for.

The real Monday risk is not in this card's code. Two cheap items could stop NIS-30 on the first
produce, and the plan holds both loosely. They are below.

## Smallest version that is right, and its size

- `EntraOAuthBearerLoginCallbackHandler`: about 60-80 code lines (configure, handle, the token
  mapping, two refusals).
- messaging/pom.xml: about 15-20 lines.
- So about 80-100 banded code lines: the top of S, or the bottom of M. Planned M is honest, because
  estimates run low. Tests are reported beside the band, not in it (card-plan "What the size band
  counts"): about 150-200 test lines for the unit and slice tests together.
- Where it will grow: (1) `principalName()`, which the plan leaves out (Investigator #15). The
  compiler will force it, so it costs a decision, not lines. (2) Fighting relaxed binding of the
  `sasl.jaas.config` map key in the slice test. That is real work worth doing (below).
- Re-plan trigger: about 600 code lines follows the rule, but it is slack for a single class. If code
  passes about 200 lines, ask why before going on. It almost certainly means drifting toward option A
  or C.

Keep, all of it:
- **The host check** (servicebus only, exactly one host). Without it, a bearer token for our
  namespace could go to another broker, which is next to never-exempt 1. It costs about 5 lines.
- **The slice test through `SystemEnvironmentPropertySource`.** A misbound env name is the one failure
  that would otherwise show up only on Monday in Azure. This test moves it to Sunday on a laptop.

## Trim or defer (each with "if we do nothing")

1. **Drop "Run forest.py".** It has no wiring in this repo (Investigator: no `tools/forest/`).
   If we do nothing: nothing is lost on a one-class card, and the builder does not spend time
   wiring a tool.
2. **The four config-path assertions (producer, consumer, admin, KafkaTemplate)**: keep them, but as
   one parameterised check, not four tests. If we do nothing: about 20 extra test lines. Harmless,
   so this is not worth a review comment.
3. **Laptop produce against NIS-25's namespace**: do it only if the namespace already exists when the
   build is otherwise done, timeboxed at 30 minutes, read-only, adding no role. Whether a missing
   role shows up as an authentication error or an authorization error is my guess, not something
   checked, so a confusing result is not a blocker. If we do nothing: the first real sign-in happens
   at NIS-30 on Monday, as AC5 already accepts.

## Do now (cheap, and it protects Monday)

1. **Idempotence: answer it, don't just note it.** All three yml set `enable.idempotence: true`
   (Investigator #6). Check Microsoft's "Kafka feature differences" page during the build. If Event
   Hubs does not support idempotent producers, the fix is an env override for Deploy (an
   `SPRING_KAFKA_PRODUCER_PROPERTIES_*` name), not code. Write that name on this card and on NIS-25
   with the other four. If we do nothing: NIS-30 may fail on its first produce on Monday, the day
   with the least slack.
2. **mock-cis has no `KAFKA_BOOTSTRAP_SERVERS` in apps.bicep** (Investigator #11), but its yml
   requires the variable. Deploy owns that fix. This card adds one line on NIS-25 next to the env
   names, and nothing in Bicep. If we do nothing: mock-cis fails at startup in Azure, and the move
   flow stops at SENT_TO_BILLING anyway.
3. **Do not say "the shared env block".** Deploy decides where the env goes: per app, as today, or in
   `common`. Putting it in `common` is harmless for notification-worker, and NIS-18 would then get
   it for free. The plan should give the names, not their place in Bicep. If we do nothing: a
   needless constraint on Deploy's lane.

## Lanes and calendar

- No cross-lane build: Bicep stays with Deploy. NIS-22 (Platform's tracing work) conflicts only in
  messaging/pom.xml, because this card does not touch `OutboxRelay.java`. Telling Platform is enough.
- Fit: Sunday is "end to end locally". This card adds nothing to local except a test, so it fits
  Sunday afternoon and evening. Aim to merge by Sunday night. If it has not merged by Monday 09:00,
  tell Deploy, since the noon due time feeds the 6 PM Azure decision.
- Review loop guard: the round 3 trigger stands. Findings about the token mapping's optional fields
  are polish unless they leak the token.

## Slope verdict

Flat. One class in the shared module that is already the home for Kafka concerns. It adds one
dependency, already shipped by payment-processor at the same version. It is not a patch on a concern
that has no home. It is the right place, done once.

## Recommendation

Approve the plan as written, with three changes, ranked:
1. Resolve idempotence during the build, and record any override env name with the other four.
2. Note mock-cis's missing bootstrap variable on NIS-25.
3. Drop the forest step.

## What would change my mind

- If the slice test shows relaxed binding cannot carry the jaas key (for example, the map key gets
  mangled), option C, the EnvironmentPostProcessor, becomes the smaller honest fix and is worth a
  re-plan.
- If NIS-25's namespace will not exist before Monday noon, the laptop check drops out entirely.
