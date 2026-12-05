"""The lane roster: which Claude Code SESSION holds each lane of a project (TASK-557).

Ported from Stocker (stocker-v2 main 244d8f2ba) by NIS-1, 2026-12-05, without Stocker's collision
holds (holds.py): a release no longer clears holds. TASK-NNN references are Stocker's history.

Two commands share this module, so they read one contract:

    claude-lane                     print the roster, with which sessions are live
    claude-lane <Lane>              THIS session takes <Lane> (run it in your own session at takeover)
    claude-lane --release <Lane>    drop your own entry (a successor's claim replaces it anyway)
    claude-lane --history [<Lane>]  every session that has held each lane, newest first (TASK-651)
    claude-lane --holder <Lane> [--json]   who holds <Lane> now, in one line or one JSON object, for
                                    a skill to read instead of parsing the listing (TASK-558)

    resume-lane                     print the roster, with which sessions are live
    resume-lane <lane>              bring that lane's session back: cd <cwd> && claude --resume <id>
    resume-lane <lane> --print      only print that command
    resume-lane --all               print the command for every lane whose session is not running

Both take --project <name>; see project_of() for the default.

THE CONTRACT — one roster per project, machine-local:

    ~/.claude-data/<project>/lanes.json   {"v": 1, "project": ..., "lanes": {<Lane>: ENTRY}}
        ENTRY = {"name", "session_id", "cwd", "since"}   (since: ISO-8601 with offset)
    ~/.claude-data/<project>/lanes.log    one JSON line per claim or release, never rewritten

Why a roster at all: `~/.claude/sessions/<pid>.json` already maps a session's name to its id and
cwd, but only while its process lives. After a VS Code crash nothing records which session held
which lane, and a resumed session needs its id AND the directory it was started in. A lane key is a
role ("Platform"), never a session name: names are reused across days, session ids never are.

Why it is written by the holder's OWN session: the holder is the only party that knows, and
$CLAUDE_CODE_SESSION_ID (exported into every agent shell; claude-card keys on it too) makes the
claim exact. Nobody types an id by hand.

Live means: a ~/.claude/sessions entry with that session id whose pid is alive AND whose process
start time matches the entry's procStart (a reused pid is someone else's process). UNSURE means a
live pid that cannot be proven either way: no procStart, or a start time that does not match while
the process IS a `claude` (a format change must not read as "dead"). resume-lane never starts a
second copy of a live session, --force or not: two processes on one transcript fork the
conversation. --force overrides UNSURE only.

--history reads lanes.log, never lanes.json's copy: a TENURE is a claim until the lane's next claim
by another session, or a release. Consecutive claims by one session are one tenure. It shows each
tenure's state (current / released / replaced without a release) and liveness, the transcript path
(the read-only way into an old session), and a resume command. Resuming a PAST holder makes it a
live agent that may believe it still holds the lane, so that command carries a "tell it it is
retired" note; resume-lane only ever targets the current holder.

The listing also shows each session's cards from claude-card's badge file
(~/.claude/status/<session_id>), so a revived session's work in flight is visible without a
second copy of it here.

Names: the roster records the name at CLAIM time, but a /rename changes a live session's name and a
message to the old one fails. So the listing and --history show a proven-live session's CURRENT name
(its ~/.claude/sessions entry), with the claim-time one beside it when they differ (TASK-659).

Project-agnostic on purpose (Shoebox has the same need): nothing here knows a project's lane names.
Overrides for tests: CLAUDE_DATA_DIR, CLAUDE_SESSIONS_DIR, CLAUDE_PROJECTS_DIR, CLAUDE_STATUS_DIR,
CLAUDE_BIN, CLAUDE_LANES_PROJECT.
"""
import datetime
import fcntl
import glob
import json
import os
import subprocess
import sys

HOME = os.path.expanduser('~')
DATA_DIR = os.environ.get('CLAUDE_DATA_DIR') or os.path.join(HOME, '.claude-data')
SESSIONS_DIR = os.environ.get('CLAUDE_SESSIONS_DIR') or os.path.join(HOME, '.claude', 'sessions')
PROJECTS_DIR = os.environ.get('CLAUDE_PROJECTS_DIR') or os.path.join(HOME, '.claude', 'projects')
STATUS_DIR = os.environ.get('CLAUDE_STATUS_DIR') or os.path.join(HOME, '.claude', 'status')
CLAUDE_BIN = os.environ.get('CLAUDE_BIN') or 'claude'


class Refused(Exception):
    """A refusal the user must see; the command exits 1 and changes nothing."""


# ------------------------------------------------------------------------------ the project
def project_of(explicit=None, must_exist=False, where=None):
    """The project's roster name. --project, else $CLAUDE_LANES_PROJECT, else the MAIN checkout's
    directory name for the git repo around <where> (default: the shell's cwd; a claim passes the
    SESSION's cwd, so a shell that has wandered into another repo cannot file it in the wrong
    roster). A worktree resolves to its main checkout, so every worktree of a repo shares
    its main checkout's name. Outside a repo, and only when reading (must_exist), the single roster that exists;
    with several, the caller must choose."""
    name = explicit or os.environ.get('CLAUDE_LANES_PROJECT')
    if name:
        return name
    try:
        common = subprocess.run(['git', '-C', where or os.getcwd(), 'rev-parse', '--path-format=absolute',
                                 '--git-common-dir'], capture_output=True, text=True, check=True).stdout.strip()
        return os.path.basename(os.path.dirname(common))
    except (subprocess.CalledProcessError, FileNotFoundError):
        pass
    if must_exist:
        found = sorted(os.path.basename(os.path.dirname(p))
                       for p in glob.glob(os.path.join(DATA_DIR, '*', 'lanes.json')))
        if len(found) == 1:
            return found[0]
        if found:
            raise Refused('several projects have a roster (%s); pass --project <name>' % ', '.join(found))
        raise Refused('no lane roster exists under %s' % DATA_DIR)
    raise Refused('not inside a git checkout; pass --project <name>')


def roster_paths(project):
    d = os.path.join(DATA_DIR, project)
    return d, os.path.join(d, 'lanes.json'), os.path.join(d, 'lanes.log'), os.path.join(d, 'lanes.lock')


# ------------------------------------------------------------------------------ the roster file
def read_roster(project):
    """The roster, or an empty one if the file is ABSENT. A file that exists but cannot be read is
    NOT empty: refuse, so a torn or hand-mangled roster is never silently replaced by one entry."""
    _, path, _, _ = roster_paths(project)
    if not os.path.exists(path):
        return {'v': 1, 'project': project, 'lanes': {}}
    try:
        with open(path) as f:
            r = json.load(f)
    except (OSError, ValueError) as e:
        raise Refused('cannot read %s (%s); fix or move it by hand, nothing was changed' % (path, e))
    if not isinstance(r, dict) or not isinstance(r.get('lanes'), dict):
        raise Refused('%s is not a lane roster (no "lanes" object); nothing was changed' % path)
    return r


def write_roster(project, roster):
    d, path, _, _ = roster_paths(project)
    tmp = '%s.%d.tmp' % (path, os.getpid())
    with open(tmp, 'w') as f:
        json.dump(roster, f, indent=2, sort_keys=True)
        f.write('\n')
    os.replace(tmp, path)   # atomic: a reader sees the old roster or the new one, never half


def append_log(project, record):
    _, _, log, _ = roster_paths(project)
    with open(log, 'a+b') as f:
        f.seek(0, os.SEEK_END)
        lead = b''
        if f.tell() > 0:   # a torn last line (no newline) must not swallow this record too
            f.seek(-1, os.SEEK_END)
            lead = b'' if f.read(1) == b'\n' else b'\n'
        f.write(lead + (json.dumps(record, sort_keys=True) + '\n').encode())


class locked:
    """Serialise every read-modify-write of one project's roster (two lanes can claim at once)."""
    def __init__(self, project):
        d, _, _, self.lock = roster_paths(project)
        os.makedirs(d, exist_ok=True)

    def __enter__(self):
        self.f = open(self.lock, 'a')
        fcntl.flock(self.f, fcntl.LOCK_EX)

    def __exit__(self, *exc):
        fcntl.flock(self.f, fcntl.LOCK_UN)
        self.f.close()


def lane_key(lanes, lane):
    """The existing key for <lane>, matched without regard to case, else <lane> as given."""
    for k in lanes:
        if k.lower() == lane.lower():
            return k
    return lane


# ------------------------------------------------------------------------------ sessions
class PsUnavailable(Exception):
    """`ps` could not be run, so no process can be proven alive OR gone (TASK-711 item 2)."""


def session_records(unreadable=None):
    """Every readable ~/.claude/sessions entry. When <unreadable> is a list, each entry that exists but
    cannot be read as one (torn mid-rewrite, malformed) and might still belong to a live process is
    appended to it: its filename's pid is a live claude process (TASK-711 item 2, review F5)."""
    out = []
    for p in sorted(glob.glob(os.path.join(SESSIONS_DIR, '*.json'))):
        try:
            with open(p) as f:
                r = json.load(f)
        except (OSError, ValueError):
            r = None
        if isinstance(r, dict) and r.get('sessionId'):
            out.append(r)
        elif unreadable is not None:
            # Counts only if its filename's pid is a live `claude` process: a reused pid, or a stray
            # file not named for a pid, must not make every ended session UNSURE for good (review F5).
            stem = os.path.basename(p)[:-5]
            try:
                alive = stem.isdigit() and utc_start_of(int(stem)) is not None and comm_of(int(stem)) == 'claude'
            except PsUnavailable:
                alive = True
            if alive:
                unreadable.append(p)
    return out


def utc_start_of(pid):
    """The process's start time as `ps` prints it in UTC, whitespace-normalised; None if gone.
    Raises PsUnavailable when `ps` cannot be run: that proves nothing either way."""
    try:
        s = subprocess.run(['ps', '-o', 'lstart=', '-p', str(pid)], capture_output=True, text=True,
                           env=dict(os.environ, TZ='UTC', LC_ALL='C')).stdout
    except OSError as e:
        raise PsUnavailable('ps cannot be run (%s)' % e)
    return ' '.join(s.split()) or None


def comm_of(pid):
    try:
        s = subprocess.run(['ps', '-o', 'comm=', '-p', str(pid)], capture_output=True, text=True).stdout
    except FileNotFoundError:
        return ''
    return os.path.basename(s.strip())


def live_record(session_id):
    """(record, None) if a live process PROVABLY holds <session_id>, (None, None) if none does, and
    (record, reason) if a live pid can be proven neither way. Every entry is examined first: one
    entry that proves the session live outranks a doubtful leftover."""
    doubt = None
    unreadable = []
    for r in session_records(unreadable):
        if r.get('sessionId') != session_id:
            continue
        pid = r.get('pid')
        if not isinstance(pid, int):
            continue
        try:
            started = utc_start_of(pid)
        except PsUnavailable as e:
            doubt = doubt or (r, str(e))
            continue
        if started is None:
            continue   # the pid is gone: this entry is a leftover from a crash
        want = ' '.join(str(r.get('procStart') or '').split())
        if want and started == want:
            return r, None
        if not want:
            doubt = doubt or (r, 'pid %d is alive but its session entry has no procStart to check it against' % pid)
        elif comm_of(pid) == 'claude':
            doubt = doubt or (r, 'pid %d is a live claude process, but its start time (%s) does not match its '
                                 'session entry (%s)' % (pid, started, want))
        # else: a different start time on a non-claude process: the pid was reused by someone else
    if doubt:
        return doubt
    if unreadable and session_id:
        # Not found among the readable entries, but an entry that might be this session's could not be
        # read: "cannot read" is UNSURE, never gone (TASK-711 item 2; TASK-703 round 3 F3).
        return ({'sessionId': session_id}, 'a session entry could not be read (%s), so session %s cannot '
                'be proven gone' % (', '.join(os.path.basename(p) for p in unreadable), session_id))
    return (None, None)


def own_session():
    """This agent's session, from $CLAUDE_CODE_SESSION_ID and its ~/.claude/sessions entry."""
    sid = os.environ.get('CLAUDE_CODE_SESSION_ID')
    if not sid:
        raise Refused('CLAUDE_CODE_SESSION_ID is not set: run claude-lane from inside the Claude Code '
                      'session that is taking the lane')
    rec, doubt = live_record(sid)
    if rec is None or doubt:
        raise Refused('session %s is not a live entry in %s%s; nothing was changed'
                      % (sid, SESSIONS_DIR, ' (%s)' % doubt if doubt else ''))
    if not rec.get('cwd'):
        raise Refused('session %s has no cwd in %s; nothing was changed' % (sid, SESSIONS_DIR))
    return {'name': rec.get('name') or '', 'session_id': sid, 'cwd': rec['cwd']}


def transcript_of(session_id):
    hits = glob.glob(os.path.join(PROJECTS_DIR, '*', session_id + '.jsonl'))
    return hits[0] if hits else None


def now_iso():
    return datetime.datetime.now().astimezone().isoformat(timespec='seconds')


# ------------------------------------------------------------------------------ commands
def claim(explicit_project, lane):
    me = own_session()
    project = project_of(explicit_project, where=me['cwd'])
    with locked(project):
        roster = read_roster(project)
        key = lane_key(roster['lanes'], lane)
        prev = roster['lanes'].get(key)
        entry = dict(me, since=now_iso())
        roster['lanes'][key] = entry
        roster['v'], roster['project'] = 1, project
        write_roster(project, roster)
        append_log(project, dict(entry, at=entry['since'], action='claim', lane=key, replaced=prev))
    was = ''
    if prev and prev.get('session_id') != me['session_id']:
        was = '; was %s (session %s)' % (name_now(prev), prev.get('session_id'))
    print('%s: %s (session %s, %s) holds it now in the %s roster%s'
          % (key, me['name'] or '?', me['session_id'], me['cwd'], project, was))


def release(project, lane, force=False):
    sid = os.environ.get('CLAUDE_CODE_SESSION_ID')
    with locked(project):
        roster = read_roster(project)
        key = lane_key(roster['lanes'], lane)
        cur = roster['lanes'].get(key)
        if cur is None:
            print('%s: not in the roster; nothing to release' % lane)
            return
        if cur.get('session_id') != sid and not force:
            raise Refused('%s is held by %s (session %s), not this session; nothing was changed '
                          '(--force to remove it anyway)' % (key, name_now(cur), cur.get('session_id')))
        del roster['lanes'][key]
        write_roster(project, roster)
        append_log(project, dict(cur, at=now_iso(), action='release', lane=key, by_session=sid, forced=bool(force)))
    print('%s: released (was %s, session %s)' % (key, name_now(cur), cur.get('session_id')))


def cards_of(session_id):
    """The cards claude-card says this session is actively on (its badge file), or ''."""
    try:
        with open(os.path.join(STATUS_DIR, session_id)) as f:
            return ', '.join(line.strip() for line in f if line.strip())
    except OSError:
        return ''


def display_name(claimed, live):
    """The name to ADDRESS a session by. A /rename changes a live session's name, and a message to
    the old one fails (TASK-659), so a PROVEN-live entry's current name comes first, with the
    claim-time name beside it when they differ. <live> is that entry, or None when the session is
    not proven live: then the claim-time name is the only one known."""
    claimed = claimed or ''
    current = (live or {}).get('name') or ''
    if not current or current == claimed:
        return claimed or '?'
    return '%s (claimed as %s)' % (current, claimed or '?')


def name_now(entry):
    """display_name for one roster entry, reading its liveness (claim and release messages)."""
    rec, doubt = live_record(entry.get('session_id', ''))
    return display_name(entry.get('name'), rec if doubt is None else None)


def state_of(entry, rec, doubt):
    if rec is not None and doubt is None:
        return 'LIVE pid %d' % rec['pid']
    if rec is not None:
        return 'UNSURE (%s)' % doubt
    if not transcript_of(entry.get('session_id', '')):
        return 'NOT RUNNING, and no transcript found'
    return 'not running'


def show(project):
    roster = read_roster(project)
    lanes = roster['lanes']
    _, path, _, _ = roster_paths(project)
    if not lanes:
        print('%s: the roster is empty (%s)' % (project, path))
        return
    print('%s lane roster (%s)' % (project, path))
    rows = []
    for k in sorted(lanes, key=str.lower):
        e = lanes[k]
        rec, doubt = live_record(e.get('session_id', ''))   # read ONCE per entry
        rows.append((k, e, display_name(e.get('name'), rec if doubt is None else None), state_of(e, rec, doubt)))
    w = max(len(k) for k in lanes)
    nw = max([18] + [len(r[2]) for r in rows])
    for k, e, name, state in rows:
        print('  %-*s  %-*s %s  since %s  [%s]' % (w, k, nw, name, e.get('session_id'), e.get('since', '?'), state))
        cards = cards_of(e.get('session_id', ''))
        print('  %-*s  %s%s' % (w, '', e.get('cwd'), '   cards: ' + cards if cards else ''))


def holder(project, lane, as_json=False):
    """Who holds <lane> now (TASK-558): the nis-pickup skill reads this to know whom to message.
    The NAME is the one to address the session by (display_name: a live session's current name), and
    STATE is one of live / unsure / not-running / vacant. Vacant is an answer, not an error: the lane
    has no entry, which is what a release or a never-claimed lane leaves; the lanes there ARE are
    listed beside it so a misspelt lane is visible. An unreadable roster still refuses (exit 1)."""
    roster = read_roster(project)
    key = lane_key(roster['lanes'], lane)
    e = roster['lanes'].get(key)
    known = sorted(roster['lanes'], key=str.lower)
    if e is None:
        out = {'lane': lane, 'project': project, 'state': 'vacant', 'lanes': known, 'name': None, 'address': None,
               'claimed_name': None, 'session_id': None, 'cwd': None, 'since': None, 'pid': None, 'doubt': None,
               'transcript': None, 'cards': [], 'is_me': False}   # the held shape, so a reader never meets a KeyError
        if as_json:
            print(json.dumps(out, sort_keys=True))
        else:
            print('%s: vacant in the %s roster (lanes: %s)' % (lane, project, ', '.join(known) or 'none'))
        return
    sid = e.get('session_id', '')
    rec, doubt = live_record(sid)   # read ONCE
    state = 'live' if rec is not None and doubt is None else ('unsure' if rec is not None else 'not-running')
    out = {'lane': key, 'project': project, 'state': state,
           'name': display_name(e.get('name'), rec if doubt is None else None),
           'address': ((rec or {}).get('name') if doubt is None else None) or e.get('name') or '',
           'claimed_name': e.get('name') or '', 'session_id': sid, 'cwd': e.get('cwd'),
           'since': e.get('since'), 'pid': (rec or {}).get('pid'), 'doubt': doubt,
           'transcript': transcript_of(sid),
           'cards': [c.strip() for c in cards_of(sid).split(',') if c.strip()],
           'is_me': bool(sid) and sid == os.environ.get('CLAUDE_CODE_SESSION_ID'), 'lanes': known}
    if as_json:
        print(json.dumps(out, sort_keys=True))
    else:
        print('%s: %s (session %s) %s%s%s' % (
            key, out['name'], sid, state_of(e, rec, doubt), '; this session' if out['is_me'] else '',
            '; cards: ' + ', '.join(out['cards']) if out['cards'] else ''))


def read_log(project):
    """lanes.log's records in order, and how many lines could not be read (a torn last line is
    possible: the log is appended to, never rewritten). An absent log is no history."""
    _, _, log, _ = roster_paths(project)
    recs, bad = [], 0
    try:
        with open(log) as f:
            for line in f:
                if not line.strip():
                    continue
                try:
                    r = json.loads(line)
                except ValueError:
                    bad += 1
                    continue
                if isinstance(r, dict) and r.get('lane') and r.get('session_id') and r.get('action') in ('claim', 'release'):
                    recs.append(r)
                elif isinstance(r, dict) and str(r.get('action', '')).startswith('hold-'):
                    continue   # TASK-703's hold records share the log; they are not tenures
                else:
                    bad += 1
    except FileNotFoundError:
        return None, 0
    return recs, bad


def tenures(recs):
    """{lane key: [tenure, ...] oldest first}. A tenure is {name, session_id, cwd, from, until, how},
    how = 'released' | 'replaced' | None (still open). Lanes match without regard to case."""
    out = {}
    for r in recs:
        key = lane_key(out, r['lane'])
        ts = out.setdefault(key, [])
        cur = ts[-1] if ts and ts[-1]['how'] is None else None
        if r['action'] == 'claim':
            if cur and cur['session_id'] == r['session_id']:
                cur['name'] = r.get('name') or cur['name']   # a re-claim after a /rename refreshes it
                continue   # the same session claiming again: still one tenure
            if cur:
                cur['until'], cur['how'] = r.get('at'), 'replaced'
            ts.append({'name': r.get('name') or '', 'session_id': r['session_id'], 'cwd': r.get('cwd') or '',
                       'from': r.get('at'), 'until': None, 'how': None})
        elif cur and cur['session_id'] == r['session_id']:
            cur['until'], cur['how'] = r.get('at'), 'released'
            if r.get('forced') and r.get('by_session') != r['session_id']:
                cur['how'] = 'released by %s (forced)' % (r.get('by_session') or '?')
    return out


def _hm(iso):
    return (iso or '?').replace('T', ' ')[:16]


def history(project, lane=None):
    recs, bad = read_log(project)
    _, _, log, _ = roster_paths(project)
    if recs is None:
        print('%s: no lane history yet (%s does not exist)' % (project, log))
        return
    by_lane = tenures(recs)
    try:   # only to mark the current holder: a broken lanes.json must not hide the log (review F3)
        current, roster_note = read_roster(project)['lanes'], None
    except Refused as e:
        current, roster_note = {}, str(e)
    # A current holder whose claim line was lost still heads its lane (review F4).
    for k, e in current.items():
        key = lane_key(by_lane, k)
        ts = by_lane.setdefault(key, [])
        if not any(t['how'] is None and t['session_id'] == e.get('session_id') for t in ts):
            ts.append({'name': e.get('name') or '', 'session_id': e.get('session_id', ''), 'cwd': e.get('cwd') or '',
                       'from': e.get('since'), 'until': None, 'how': None, 'note': 'its claim is not in the log'})
    if lane is not None:
        key = lane_key(by_lane, lane)
        if key not in by_lane:
            raise Refused('%s has no history in the %s roster (lanes: %s)'
                          % (lane, project, ', '.join(sorted(by_lane, key=str.lower)) or 'none'))
        by_lane = {key: by_lane[key]}
    holders = {e.get('session_id'): k for k, e in current.items()}   # session -> the lane it holds NOW
    print('%s lane history (%s), newest first' % (project, log))
    if bad:
        print('  (%d line(s) of the log could not be read and are left out)' % bad)
    if roster_note:
        print('  (the current holders are unknown: %s)' % roster_note)
    offered = {}   # session -> where its one resume command was printed (review F6)
    for key in sorted(by_lane, key=str.lower):
        print(key)
        holder = current.get(lane_key(current, key), {}).get('session_id')
        rows = []
        for t in reversed(by_lane[key]):
            rec, doubt = live_record(t['session_id'])   # read ONCE per tenure (review F9)
            rows.append((t, rec, doubt, display_name(t['name'], rec if doubt is None else None)))
        nw = max([18] + [len(r[3]) for r in rows])   # one name column per lane (TASK-659 review F2)
        for t, rec, doubt, name in rows:
            sid = t['session_id']
            is_current = t['how'] is None and sid == holder
            how = 'current' if is_current else (t['how'] or 'open, but not the current holder')
            until = 'now' if is_current else _hm(t['until']) if t['until'] else '?'
            if rec is not None and doubt is None:
                state = 'LIVE pid %d' % rec['pid']
            elif rec is not None:
                state = 'UNSURE (%s)' % doubt
            else:
                state = 'not running'
            tr = transcript_of(sid)
            print('  %-*s %s  %s -> %-16s  %-9s [%s]%s' % (nw, name, sid, _hm(t['from']), until, how, state,
                                                             '  (%s)' % t['note'] if t.get('note') else ''))
            print('      transcript: %s' % (tr or 'none found under %s' % PROJECTS_DIR))
            if sid in holders:   # holds a lane NOW (this one or another): never "retired" (review F1)
                print('      resume: resume-lane %s' % holders[sid])
            elif rec is not None:   # still running: a resume would start a second copy of it
                print('      %s: talk to it there; do not resume it%s'
                      % ('still running (pid %s)' % rec['pid'] if rec.get('pid') else 'may still be running',
                         '' if doubt is None else ' (%s)' % doubt))
            elif sid in offered:
                print('      resume: see its line under %s (one command per session)' % offered[sid])
            elif not tr:
                pass
            elif not os.path.isdir(t['cwd'] or ''):   # review F5
                print('      cannot resume: its directory %s no longer exists' % (t['cwd'] or '?'))
            else:
                offered[sid] = key
                print('      resume (a PAST holder: tell it first that it no longer holds %s): %s'
                      % (key, resume_command(t)))


def resume_command(entry):
    return 'cd %s && %s --resume %s' % (sh_quote(entry['cwd']), CLAUDE_BIN, entry['session_id'])


def sh_quote(s):
    return "'" + s.replace("'", "'\\''") + "'"


def resume(project, lane, print_only=False, force=False):
    roster = read_roster(project)
    key = lane_key(roster['lanes'], lane)
    e = roster['lanes'].get(key)
    if e is None:
        raise Refused('%s is not in the %s roster (lanes: %s)'
                      % (lane, project, ', '.join(sorted(roster['lanes'], key=str.lower)) or 'none'))
    rec, doubt = live_record(e['session_id'])
    if rec is not None and doubt is None:   # proven live: never a second copy, --force or not
        print('%s: session %s is already running (pid %d, %s); nothing started'
              % (key, e['session_id'], rec['pid'], rec.get('name') or '?'))
        return
    if rec is not None and not force:
        raise Refused('%s: %s; not starting a possible second copy (--force to resume anyway)' % (key, doubt))
    if not transcript_of(e['session_id']):
        raise Refused('%s: no transcript for session %s under %s; claude --resume would fail'
                      % (key, e['session_id'], PROJECTS_DIR))
    if not os.path.isdir(e['cwd']):
        raise Refused('%s: the session\'s directory %s no longer exists' % (key, e['cwd']))
    cmd = resume_command(e)
    if print_only:
        print(cmd)
        return
    print('%s: %s' % (key, cmd), file=sys.stderr)
    os.chdir(e['cwd'])
    os.execvp(CLAUDE_BIN, [CLAUDE_BIN, '--resume', e['session_id']])


def resume_all(project):
    roster = read_roster(project)
    if not roster['lanes']:
        raise Refused('the %s roster is empty' % project)
    # ONE line per SESSION, never per lane: a session can hold several keys (the coordinator also
    # works Platform), and two pasted copies of one resume fork its transcript.
    by_session = {}
    for k in sorted(roster['lanes'], key=str.lower):
        e = roster['lanes'][k]
        by_session.setdefault(e.get('session_id', ''), (e, []))[1].append(k)
    print('# nothing has been started: run each command below in its OWN terminal.')
    print('# One line per session; sessions already running are skipped.')
    for sid, (e, keys) in by_session.items():
        label = ', '.join(keys)
        rec, doubt = live_record(sid)
        if rec is not None:
            print('# %s: %s' % (label, 'already running (pid %d)' % rec['pid'] if doubt is None else doubt))
        elif not transcript_of(sid):
            print('# %s: no transcript for session %s' % (label, sid))
        elif not os.path.isdir(e.get('cwd') or ''):
            print('# %s: the session\'s directory %s no longer exists' % (label, e.get('cwd')))
        else:
            print('%s    # %s' % (resume_command(e), label))


# ------------------------------------------------------------------------------ entry points
def _take(args, flag):
    if flag in args:
        i = args.index(flag)
        if i + 1 >= len(args):
            raise Refused('%s needs a value' % flag)
        v = args[i + 1]
        del args[i:i + 2]
        return v
    return None


def _flag(args, flag):
    if flag in args:
        args.remove(flag)
        return True
    return False


def main_claude_lane(argv):
    args = list(argv)
    try:
        project = _take(args, '--project')
        rel = _take(args, '--release')
        force = _flag(args, '--force')
        hist = _flag(args, '--history')
        hold = _take(args, '--holder')
        as_json = _flag(args, '--json')
        if (any(a.startswith('-') for a in args) or len(args) > 1 or (rel and args) or (force and not rel)
                or (hist and (rel or force)) or (hold and (args or rel or force or hist))
                or (as_json and not hold) or (hold is not None and (not hold.strip() or hold.startswith('-')))):
            raise Refused('usage: claude-lane [<Lane> | --release <Lane> [--force] | --history [<Lane>] | '
                          '--holder <Lane> [--json]] [--project <name>]')
        if hold:
            holder(project_of(project, must_exist=True), hold, as_json)
        elif hist:
            history(project_of(project, must_exist=True), args[0] if args else None)
        elif rel:
            try:   # like a claim, the roster is the one around THIS session's cwd when it is known
                where = own_session()['cwd']
            except Refused:
                where = None
            release(project_of(project, where=where), rel, force)
        elif args:
            claim(project, args[0])
        else:
            show(project_of(project, must_exist=True))
    except Refused as e:
        print('claude-lane: %s' % e, file=sys.stderr)
        return 1
    return 0


def main_resume_lane(argv):
    args = list(argv)
    try:
        project = _take(args, '--project')
        print_only = _flag(args, '--print')
        force = _flag(args, '--force')
        all_ = _flag(args, '--all')
        if (any(a.startswith('-') for a in args) or len(args) > 1 or (all_ and args)
                or ((print_only or force) and not args)):
            raise Refused('usage: resume-lane [<lane> [--print] [--force] | --all] [--project <name>]')
        p = project_of(project, must_exist=True)
        if all_:
            resume_all(p)
        elif args:
            resume(p, args[0], print_only, force)
        else:
            show(p)
    except Refused as e:
        print('resume-lane: %s' % e, file=sys.stderr)
        return 1
    return 0
