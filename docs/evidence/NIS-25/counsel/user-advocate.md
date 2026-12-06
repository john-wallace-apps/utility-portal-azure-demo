# NIS-25 counsel: User advocate (plan mode, 2026-12-06)

Plan read at 9931083, with the Investigator's corrections taken as fact.

## My read

**It is the next thing for the demo.** Handoff section 4 puts Azure on Monday. Every Deploy card after this one waits on it (NIS-26, 27, 28 and 34), and so does NIS-29. Provisioning on Sunday finds the Azure surprises a day early: seven resource providers are NotRegistered (Investigator row 6), and quota or region problems may turn up. The Monday 6 PM fallback decision then rests on facts, not hope. The plan's scope (provision only, placeholder images, full `azd up` left to NIS-30) is the right smallest version.

**But John's "ok" was given to a false premise, so it is not consent for this spend.** He agreed to "first deploy on the free trial credit". The subscription is Pay-As-You-Go with the spending limit off (row 1). Any credit left is unknown, and past it the charges go to his card. A budget alert only emails; it stops nothing. The gated question must be asked again with the real facts: the offer type, a rough cost per day, and "the alert does not cap spend". My guess, unchecked against pricing pages: three apps at min 1 replica, Event Hubs Standard, Service Bus Standard, Postgres B1ms and ACR Basic come to a few dollars a day, so about $10-25 between Sunday and Wednesday, and well over $25 for a full month left running. The Operator seat should put a checked number on it before John is asked.

**The plan as written could kill the demo's safety net.** An azd env named `dev` gives `rg-upd-dev`. That resource group already holds NIS-33's Service Bus namespace (row 3), and the tunnel fallback needs it until 2026-12-09. The plan's own "`azd down --purge` proven once" would then delete the fallback's queue. Name the env something else (`demo` gives `rg-upd-demo`) and add a check that refuses `dev`. This is the one change I would hold the build for.

## Demo audience

- **Names on screen.** If John opens the resource group in the portal mid-walkthrough, `upd`-prefixed names with a tag such as `app=demo-utility-co` read cleanly and use no real brand. Keep that.
- **min 1 replica is right from the audience's side too.** A cold start in front of interviewers would be a visible stall.
- **A stopped Postgres is a dead end on demo day.** Architecture section 4 and handoff gotchas say to stop Postgres when idle. The plan does not mention it. Once anyone stops it, the portal shows errors until it is started again. Leave one line for NIS-30 or the demo runbook: "start Postgres and check `/actuator/health` before the demo". This card builds nothing for it.
- **SFTP is billed hourly** and is enabled only for the demo. HNS is needed now (it is a one-way setting); enabling SFTP is not.

## The biggest demo risk is outside this card

Plan conflict 1: on Azure, Event Hubs takes managed identity only. No service has the OAUTHBEARER code for that (row 26), so the **move flow, the centrepiece of the demo, stops at SENT_TO_BILLING on Azure**. The seam card for Services (and the line on a Data card for the processor) should go to John tonight in the same message as this plan, not after provisioning. Otherwise Monday's Azure run fails on the demo's main path, and the infrastructure here is correct but shows nothing.

## Smallest right version

Size: the plan as written (L, Bicep about 600-800 lines), plus three changes:
1. **Re-ask the gate with the true facts**: Pay-As-You-Go, spending limit off, an estimated cost per day, and that the budget only alerts. Also ask whether $25 is still the alert level he wants, or a lower one such as $10, since it does not cap anything.
2. **Do not reuse the `dev` env name**, and add a guard in a script or the test. Without it, `azd down` deletes the tunnel fallback's namespace.
3. **Raise the Kafka managed-identity seam card now**, in the same message to John.

AC #1 reword ("azd provision ... azd down --purge"): agree. Also drop "clean subscription", because it is not clean (row 2). Fix the description's stale "three hubs" (it is six) and add NIS-34 to its Blocks line; John reads the card.

On Mock CIS ingress, I favour option (a): the clerk's path is the same, and it costs nothing. The audience-table conflict (rows 25 and 17) belongs to the Architect and Security seats.

## Slope

Fine. One card, one home for topic rights. It builds no feature that nobody will see, except the deployer-IP rule and soft delete, which are cheap and serve NIS-34 and the file demo.

## What would change my mind

- If John has seen his Credits page and credit remains with a known balance, change 1 shrinks to stating the balance.
- If the Operator's checked estimate is under about $1 a day, the cost line becomes a footnote.
- If Services says OAUTHBEARER is an hour's config change with no pom change, change 3 can wait until after provisioning.
