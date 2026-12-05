# The Senior Counsel: this project's local page

The practice is the shared `docs/process/shared/senior-counsel.md`: what the counsel is, the
Investigator first, the core seats, how every counselor works, calibration and the record. This page
holds only what is local. The procedure is the `nis-counsel` skill (ported by NIS-1 from
`stocker-counsel`); each seat's checklist is its agent file `.claude/agents/counsel-<seat>.md`.

**Why here.** Front-loading judgement onto the plan is cheaper than finding it in review, and four
days leaves no room for a card that turns out to be the wrong thing. It also mirrors the job: an
architecture review board for work done by others.

## Who sits

The **Investigator** (`counsel-investigator`) runs first, every time, so the seats argue from facts in
the repo and the docs, not memory or guesses.

**Core four, on every counselled card:**

| Seat (agent) | Reads | Guards against |
|---|---|---|
| **User advocate** (`counsel-user-advocate`): the customer AND the ops clerk, and the demo audience | the PRD, the design, John's words on the card | work that is not the next thing; screens or steps that confuse; anything that would embarrass the demo |
| **Risk steward** (`counsel-risk`) | the never-exempt class; the paths the change touches | irreversible harm (payments, data leaks, auth), AND ceremony on what can be undone |
| **Architect** (`counsel-architect`) | the architecture, ADRs, contracts | seams crossed without a contract; duplicated knowledge; local shortcuts that will not survive Azure |
| **Pragmatist** (`counsel-pragmatist`) | the plan's size, NOT DOING, the deadline | over-engineering for a four-day demo; building what another lane owns; review loops |

**Situational seats, at most two per card, named in the plan by trigger:**

| Seat (agent) | Triggered by |
|---|---|
| **Operator** (`counsel-operator`) | Azure resources, deploys, Container Apps jobs, the Logic App, the tunnel fallback, cost, anything that runs on a schedule |
| **Compliance and security** (`counsel-security`) | auth, roles, tokens, secrets, Key Vault, managed identity, customer data, anything exposed beyond the machine |

## When it is convened

- every contract card (the three seams and the payment file);
- every card planned M or larger;
- every seam card, and a change to a ratified contract;
- every change to `.claude/**` or `docs/process/**` (one second reader at least);
- the design docs, once, at the start (PRD, architecture, ADRs).

Not on S cards (shared `card-plan.md`).

## The record

The synthesis goes on the card as one note: each seat's position in two lines, where they disagreed,
the recommendation, and what John decided. John decides; the counsel advises.
