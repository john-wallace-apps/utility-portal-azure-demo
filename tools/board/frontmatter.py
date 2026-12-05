"""Minimal reader for backlog.md card frontmatter (no PyYAML on this machine). Ported from Stocker by
NIS-1; `ready` is new here.
Handles scalars, folded/literal block titles (>- / > / |), inline [] and '- item' lists."""
import sys, os, glob, re

def parse(fm: str) -> dict:
    out, lines, i = {}, fm.splitlines(), 0
    while i < len(lines):
        m = re.match(r"^([A-Za-z_][\w-]*):\s*(.*)$", lines[i])
        if not m: i += 1; continue
        k, v = m.group(1), m.group(2).strip(); i += 1
        if v in (">-", ">", "|", "|-"):
            buf = []
            while i < len(lines) and (lines[i].startswith("  ") or lines[i] == ""):
                buf.append(lines[i].strip()); i += 1
            out[k] = " ".join(x for x in buf if x)
        elif v == "":
            buf = []
            while i < len(lines) and re.match(r"^\s+-\s", lines[i]):
                buf.append(re.sub(r"^\s+-\s*", "", lines[i]).strip().strip("'\"")); i += 1
            out[k] = buf
        elif v == "[]":
            out[k] = []
        else:
            out[k] = v.strip("'\"").replace("''", "'")
    return out

def cards(d):
    for f in glob.glob(os.path.join(d, "nis-*.md")):
        parts = open(f, errors="replace").read().split("---", 2)
        if len(parts) < 3: continue
        fm = parse(parts[1])
        if fm.get("id"): yield f, fm

def lane(d, lane, limit):
    rows = []
    for f, fm in cards(d):
        if str(fm.get("status", "")).lower() != lane.lower(): continue
        o = fm.get("ordinal"); o = float(o) if o not in (None, "") else float("inf")
        a = fm.get("assignee") or []; a = a if isinstance(a, list) else [a]
        a = ",".join(str(x).lstrip("@") for x in a) or "-"
        rows.append((o, fm["id"], str(fm.get("priority") or "-"), a, str(fm.get("title", ""))))
    rows.sort(key=lambda r: (r[0], id_key(r[1])))
    if limit: rows = rows[:limit]
    for o, i, p, a, t in rows:
        print(f"{i:<10} {p:<7} @{a:<7} {t[:110]}")

def id_key(cid):
    return [float(x) for x in re.sub(r"^[A-Za-z]+-", "", cid).split(".") if x.replace(".", "").isdigit()]

def deps_of(fm):
    """The card's dependencies as upper-case ids; inline [A, B] and '- A' lists both read."""
    d = fm.get("dependencies") or []
    if isinstance(d, str):
        d = [x.strip().strip("'\"") for x in d.strip("[]").split(",")]
    return [x.upper() for x in d if x]

def ready(d, lane, limit):
    """The lane's cards whose every dependency is Done, in queue order. Dependencies are written
    backwards (a card lists what blocks it), so a card's own field is the whole answer. A dependency
    with no card file is NOT Done: the card is held back and the missing id named on stderr."""
    status = {str(fm["id"]).upper(): str(fm.get("status", "")) for _, fm in cards(d)}
    rows = []
    for f, fm in cards(d):
        if str(fm.get("status", "")).lower() != lane.lower(): continue
        deps = deps_of(fm)
        missing = [x for x in deps if x not in status]
        for x in missing:
            print(f"ready: {fm['id']} depends on {x}, which has no card; treated as not Done", file=sys.stderr)
        if missing or any(status[x].lower() != "done" for x in deps): continue
        o = fm.get("ordinal"); o = float(o) if o not in (None, "") else float("inf")
        rows.append((o, fm["id"], str(fm.get("title", ""))))
    rows.sort(key=lambda r: (r[0], id_key(r[1])))
    if limit: rows = rows[:limit]
    for o, i, t in rows:
        print(f"{i:<8} {t[:110]}")

if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "lane": lane(sys.argv[2], sys.argv[3], int(sys.argv[4]))
    elif cmd == "ready": ready(sys.argv[2], sys.argv[3], int(sys.argv[4]))
    else: sys.exit(f"frontmatter.py: unknown command {cmd!r} (lane | ready)")
