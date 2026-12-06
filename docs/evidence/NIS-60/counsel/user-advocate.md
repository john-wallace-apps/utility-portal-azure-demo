# NIS-60 counsel: User advocate

Plan read at dfb30c4. Investigator's corrections used as fact (notably #11: mock-cis gets no `KAFKA_BOOTSTRAP_SERVERS` in apps.bicep; #5: payment-processor's yml has no SASL comment; forest.py is not wired here).

## Read

**Is it the next thing? Yes.** John put it here himself (2026-12-06: "4. yes" to creating it, due Monday noon, and "yes" to it jumping NIS-18 (notification-worker: events to email)). It is on the demo path: PRD Monday line, "on Azure ... Event Hubs", with a 6 PM decision point. If it is missing, a move request on Azure sits at SENT_TO_BILLING forever. That is the worst kind of demo moment: no error, just a status that never changes while the interviewers watch. Losing the confirmation emails (NIS-18) costs less than losing the flow, so the queue order is right.

**The customer and the clerk see nothing of this card, and that is correct.** No screen, no wording, no states. Its demo value is (a) the move flow completes on Azure and (b) a talking point: "Event Hubs accepts Entra only, every service has its own identity with Send on its own hub, and there is no key anywhere to leak." That is a strong 30 seconds for the interviewers. The plan should hand John the line (see change 3).

**What would embarrass Monday, in order of how likely:**
1. **mock-cis cannot start on Azure** (Investigator #11). Its yml requires `${KAFKA_BOOTSTRAP_SERVERS}` with no default, and apps.bicep sets it only on account-service and the payment-processor job. The result looks the same as this card failing: account-service publishes, nobody answers, the move sticks at SENT_TO_BILLING. The plan says the env goes in "NIS-25's shared env block", but the Investigator says Kafka env is written per app today. The handoff to Deploy has to name the apps.
2. **The first produce on Event Hubs fails with UNSUPPORTED** on `enable.idempotence: true` (all three ymls, Investigator #6). The plan puts off the answer to "note it on NIS-30". NIS-30 is Monday afternoon, with the 6 PM cutoff. A dead end found then costs an hour John may not have. Settle it during this build. I am guessing whether Event Hubs supports idempotence on the tier NIS-25 chose; this session could not check it (Investigator #19).
3. **The first real sign-in happens at NIS-30.** The plan's optional laptop probe (read-only; an auth success followed by an authorization refusal) moves that first contact to Sunday for about 15 minutes. It is the cheapest risk cut in the plan. It is optional in the plan, and I would make it the default whenever NIS-25's namespace exists.

## Smallest right version

The plan as written, roughly M (one class, a pom hunk, two tests), plus the three changes below. Those add about 10 lines of card text and no code, unless idempotence turns out to be unsupported. Then it is one env override per producer, which is Deploy's line, not new code.

**Slope:** flat. One class in the one shared module. It takes over the auth concern that the yml comments already pointed at, and it adds no second mechanism. The forest.py step has no project wiring; drop it rather than add tooling (the Pragmatist's call).

## Recommendation (ranked, at most three)

1. **Name the Kafka apps in the env handoff to Deploy:** account-service, mock-cis and the payment-processor job now, and notification-worker at NIS-18. Flag on NIS-25 that mock-cis also lacks `KAFKA_BOOTSTRAP_SERVERS`. Without that, this card can be perfect and the demo still stalls at SENT_TO_BILLING.
2. **Answer idempotence in this build, not at NIS-30.** If it is unsupported, write the env override for Deploy on both cards. Also do the laptop probe if the namespace is up, so the first Entra sign-in to Event Hubs happens Sunday, not Monday.
3. **Put a two-to-three-line talk track in the knowledge-base paragraph:** Entra only, per-hub Send rights, no key exists. That lets John tell this card's story in the demo; otherwise nobody sees it.

## What would change my mind

- If NIS-25's branch already sets `KAFKA_BOOTSTRAP_SERVERS` on mock-cis in a commit newer than 2788521, change 1 shrinks to "name the apps".
- If Microsoft's docs confirm idempotent producers work on the chosen tier, change 2 shrinks to the probe.
- If NIS-25's namespace will not exist before Monday, the probe drops, and NIS-30 needs an earlier slot on Monday than the 6 PM decision allows.
