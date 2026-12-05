# One-time setup: move the agent files into `.claude/`

The planning session could not write into `.claude/` (remote tools may not). Run once from the repo
root, then commit:

```bash
mkdir -p .claude/rules
git mv setup/claude/CLAUDE.md .claude/CLAUDE.md
git mv setup/claude/rules/messages-to-john.md .claude/rules/messages-to-john.md
git rm -r --quiet setup && git commit -m "chore(process) – move agent rules into .claude"
python3 ~/Desktop/Developer/AppsInc/dev-practices/tools/dp-sync/dp-sync.py check   # expect no drift WARN
```
