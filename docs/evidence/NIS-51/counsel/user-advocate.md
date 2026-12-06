# NIS-51 (split a Deploy lane off Platform) — User advocate, rules mode

2026-12-05, against 8c7b7e4 in wt/NIS-51; Investigator's corrections taken as fact.

## My read

**This is the next thing for the demo, and John asked for it.** His word ("yes", relayed, pasted by him)
outranks any reading of the plan. The audience on Wednesday sees the Azure path; the order of work puts
Azure on Monday with a 6 PM go/no-go (NIS-30). Today the six Azure cards sit behind Platform's local work
(NIS-22 observability, NIS-24 tunnel fallback) in one session. After the split, `ready.sh Deploy` already
prints NIS-25 (Bicep and azd), so Azure can start Saturday night or Sunday instead of Monday morning. That
gives the 6 PM decision a day of slack, which is the biggest risk to the walkthrough. Nothing here is on
screen, so there is no customer, clerk or brand exposure.

**The demo paths still hold together.** Platform keeps NIS-24 (tunnel fallback), NIS-31 (demo script) and
NIS-32 (final docs), and the new Platform row names "demo script, final docs". The fallback is now less
likely to be starved by Azure work, because the Azure work moved out. NIS-31 and NIS-32 depend on NIS-30
(Deploy), so the demo script waits on the other lane's 6 PM record. That is the right order.

## What would confuse the people using it (here: John and the agents)

1. **How John starts the Deploy session.** The Done line is "John told Deploy is ready to pick up". With no
   holder and no Deploy handoff doc, `/nis-pickup Deploy` falls to step 2b and finds nothing to read. So the
   message to John should give him the exact way in: open a fresh session and take NIS-25 (Azure
   infrastructure as code) from `tools/board/ready.sh Deploy`, reading the NIS-25 notes for the seams.
   Without that, his first move hits a dead end. Size: one sentence in the message, no file change.
2. **The 6 PM call needs both lanes.** NIS-30 (Deploy) records the decision. The fallback it switches to is
   NIS-24 (Platform), and that fallback needs a tunnel redirect URI on the Entra registration, which is now
   NIS-26 (Deploy). If nobody says this, John may hear the 6 PM answer from one lane while the other lane's
   half is not ready. The smallest fix is one line on NIS-24 or NIS-30 ("redirect URI for the tunnel: ask
   Deploy, NIS-26"), the same way the plan handles other cross-lane notes. Optional, not a blocker.
3. **Stale pointer in CLAUDE.md, line 117:** the Playwright move-flow video is still "NIS card in the
   Platform lane", but NIS-23 is now in UI. This was already wrong before this card, but the PR edits that
   file anyway, and that video is the evidence the audience is most likely to see. Fixing it is a one-word
   rider. If we do nothing, a UI agent may think the video belongs to someone else.

I leave the cross-lane path friction on NIS-28 (the deploy workflow needs codeql.yml and the ruleset, both
Platform's) and the out-of-scope NIS-45 journal line to the Architect and the Pragmatist.

## Smallest right version

The commit as it stands (S: about 15 prose lines and 6 frontmatter edits), plus ranked additions:
(1) the pickup instruction in the message to John, which costs nothing; (2) the CLAUDE.md:117 word, 1 line;
(3) the optional redirect-URI note on a card. None of them adds a rule or a mechanism.

## Slope

Flat. This card turns the "until Monday" line that lanes.md already had into the split it predicted,
and it removes that line. The cost is John's attention: five sessions to watch instead of four. He
accepted that cost when he said yes.

## Recommendation

Merge after the Investigator's sync caveat (the branch is 2 behind main, and main holds the NIS-51 card's
plan). Do the first two additions. Tell the live holders, and give John the exact first step for Deploy.

## What would change my mind

If Platform's queue would get through NIS-22 and NIS-24 by Sunday midday anyway, the split would buy little
time, and adding a fifth session would cost John more attention than it saves. Nothing on the board shows
that today: both cards are still open in Platform.
