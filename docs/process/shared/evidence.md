# Evidence: a green signal is not evidence

**Compensates for:** checks that pass for the wrong reason, read as proof; "nobody told me" read as
"nothing happened". **Sunset test:** for a quarter, reviews stop finding claims backed only by a check
that was never shown to fail.

Origin: Shoebox ("A green signal is not evidence", re-learned on five cards) and Stocker
(`docs/process/evidence.md`, TASK-978). Projects keep their worked examples locally and point here.

1. **Plant the violation.** Before trusting a gate or a test, break the rule on purpose, watch the check
   go red, then revert. A passing check proves nothing about a rule nobody tried to violate.
2. **A plant that stays green is ambiguous: suspect the test before the code.** A mocked path can hide
   the planted line; prefer an override that makes the real path runnable over a stub that replaces it,
   and assert on effects, never on call counts. Read WHICH test failed: a mutant can fail for the wrong
   reason.
3. **Exercise it against something real**, not only a stub (a running server, real git, the real file).
4. **"Not told yet" and "none" are the same bytes.** Make "I have not been told" unrepresentable: omit
   the field, or publish the observation that earns it. Never coerce an absent value to zero on anything
   a wrong answer acts on. But ask what absence MEANS: the defect is the unearned assertion, not absence.
5. **A running process may hold code older than the file on disk.** Judge by what it EMITS (its start
   time against the change, then its output), never by what the repo says.
6. **Several writers of one artefact make it non-monotonic.** Enumerate every writer and sample for
   longer than the slowest one's loop before concluding a rollout landed.
7. **Parse, do not grep, structured output.** A field name can be a suffix of another; the same field can
   come from several processes: key on the discriminator.
8. **Evidence outlives the session.** Findings and the small scripts that reproduce them go in the
   project's repo; large or sensitive artefacts stay out of shared repos and are cited by path or SHA.
