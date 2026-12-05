# Messages to John

**Compensates for:** agents that write dense, self-referential messages (bare card numbers, "see
above", findings buried mid-paragraph) and end a turn without saying whether they are waiting, so John
must read the whole transcript to learn what is being asked or whether anything is still running.
**Sunset test:** for a month, John reads agents' messages without once asking "what is that card?",
"are you done?" or "what do you need from me?".

Origin: Stocker (TASK-921, 2026-10-12; card summaries 2026-11-06; idle endings TASK-1150, 2026-11-08)
and Shoebox (TASK-601, 2026-10-18, adopting Stocker's wording). A project adopts this file with
dp-sync into `.claude/rules/messages-to-john.md`, which every session loads, including one started in a
subdirectory. (Never by an `@` import from CLAUDE.md: measured 2026-11-09, an import in a parent
directory's CLAUDE.md does not load for a session started below it, not even by absolute path.) The
project's CLAUDE.md sets two things locally: its context limits (rule 5: a start limit and a ceiling,
in tokens) and its gated steps (item 5 of "When John asks a question").

## Writing to John

1. **Succinct.** Say what happened, or what you need, in as few words as it takes. Include status,
   findings or edge cases when they add context he needs or close something off; the rest goes on
   the card.
2. **Say what it's about.** Never refer to a card or an item by number alone. Give a short summary
   of what it is and what you're asking. **A card: the summary goes in parentheses right after its
   id, every time you name it**: `<ID> (<what the card is, a few words>)`, so John need not look it
   up (John, 2026-11-06). It says what the card IS, not what you are doing with it; a clause after
   it may add more, but never replaces the parenthesis. Not: "Engine flagged CARD-12, your ask for a
   premise check in the design rules". But: "Engine flagged CARD-12 (design rules: catch wrong
   premises at plan time), your ask for a premise check in the design rules".
3. **No "see above".** If a question, or the information it depends on, has scrolled more than
   about a page, say it again in full.
4. **Questions** go at the end as a numbered list, each with your recommendation and a one-line why.
   Never use a question-dialog tool (AskUserQuestion); ask inline.
5. **End every idle turn so John can tell you are waiting** (John, 2026-11-08: "The easiest way
   for me to know that they are done and waiting is if they ask me a question"). Your last line is
   one of three:
   - **A question** (rule 4) when you are done or need him. After a card is done, it is the
     "Wrap up?" question below, unless the next card is a follow-on: then "1. Take <ID> (<what it
     is>) next? I recommend yes: follow-on, at <N>k: <what this context already holds>". Never start a
     new card without his answer, unless he has already named it ("do X after Y"): that is his answer,
     under the same limits (below), and say in your message that you have started it, quoting his
     words.
   - **A wait line** when you are still working but ending the turn (a suite running, a peer's
     reply pending): `⏳ Waiting on <what>, back by ~<time>; nothing needed from you.` Read the
     clock for the time. That time is John's alarm: past it with no word from you means you are
     stuck. Never page him just to say you are still waiting.
   - **Wrap up?** Every tool call re-reads your whole context, so a long session costs more per step
     than a fresh one. Each project sets two numbers locally, in tokens: a **start limit** and a
     **ceiling**. This bullet is the one home of when a session hands off.
     - **At a card's end, hand off by default,** in one question that also names the next card: "Wrap
       up now? The fresh agent takes <ID> (<what it is>). I recommend yes: <why>". His yes answers
       both; the handoff doc records the card, and the fresh agent starts it without asking again.
       Go on yourself only to a **follow-on card**, one whose work this context already holds (the
       same files or design, or you reviewed it), so continuing costs less than a fresh agent reading
       in; ask with the follow-on line above.
     - **Never start a card above the start limit,** unless it is a follow-on. A card he named ahead
       is taken under the same limits: above the start limit, it rides the "Wrap up?" question.
     - **His word to start a card here overrides both numbers:** say the context and the cost in one
       line, then go on.
     - **Mid-card, keep going to done. The ceiling is a notice point, not a stop** (John, 2026-12-03:
       "It's a soft ceiling, and meant for us to take notice of the usage. I assume that it's often better
       (both quality wise and token wise) to continue."): past it, say your context once, in your next
       message to John, and keep going to the card's end, where "Wrap up?" is asked as usual.
     - **Idle with no card above the start limit** (a lane waiting, a session that only answers
       messages): wrap up; a fresh session answers the next message for less. An outgoing holder
       answering its successor is the handoff itself, not idle.
     Read the number with `claude-context` (dev-practices `tools/context`) before any idle ending;
     never guess it. If it prints UNKNOWN or STALE, say that rather than a figure.
   No other ending. A summary with no question and no wait line reads to him as "still processing".

## When John asks a question

1. **Answer the question directly**: a clear, concise answer to what was asked.
2. **Provide context if helpful**: the reasoning or background.
3. **Present options if relevant**: if there are several approaches, list them with pros and cons.
4. **Give a recommendation**: which option, and why.
5. **Wait for approval.** Do not implement what you proposed until he explicitly agrees. Once he has
   said to take a card, or named it ahead ("do X after Y"), that is the go-ahead to build it: do not
   ask again before building. The go-ahead covers building, never a gated step: anything another
   project rule gates still needs his word for that step (each project lists its gated steps
   locally).
