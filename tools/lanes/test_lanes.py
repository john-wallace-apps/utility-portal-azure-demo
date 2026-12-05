"""Tests for claude-lane and resume-lane (Stocker TASK-557; ported by NIS-1). Hermetic: temporary data, sessions and projects
directories, fake session entries backed by real `sleep` processes, and a fake `claude` that records
how it was called. Never reads or writes the real ~/.claude or ~/.claude-data.

    python3 tools/lanes/test_lanes.py
"""
import json
import shutil
import os
import subprocess
import sys
import tempfile
import time
import unittest

HERE = os.path.dirname(os.path.realpath(__file__))
sys.path.insert(0, HERE)
import lanes  # noqa: E402  (only for utc_start_of, the same function the tools use)

CLAIM = os.path.join(HERE, 'claude-lane')
RESUME = os.path.join(HERE, 'resume-lane')


class Env:
    def __init__(self):
        self.tmp = tempfile.TemporaryDirectory()
        t = self.tmp.name
        self.data = os.path.join(t, 'data')
        self.sessions = os.path.join(t, 'sessions')
        self.projects = os.path.join(t, 'projects')
        self.called = os.path.join(t, 'claude.called')
        for d in (self.data, self.sessions, self.projects):
            os.makedirs(d)
        self.claude = os.path.join(t, 'claude')
        with open(self.claude, 'w') as f:
            f.write('#!/bin/sh\nprintf "CWD=%%s\\nARGS=%%s\\n" "$PWD" "$*" > %s\n' % self.called)
        os.chmod(self.claude, 0o755)
        self.procs = []
        self.status = os.path.join(t, 'status')
        os.makedirs(self.status)

    def env(self, sid=None, project='proj', **extra):
        e = dict(os.environ, CLAUDE_DATA_DIR=self.data, CLAUDE_SESSIONS_DIR=self.sessions,
                 CLAUDE_PROJECTS_DIR=self.projects, CLAUDE_BIN=self.claude, CLAUDE_STATUS_DIR=self.status)
        e.pop('CLAUDE_CODE_SESSION_ID', None)
        e.pop('CLAUDE_LANES_PROJECT', None)
        if sid:
            e['CLAUDE_CODE_SESSION_ID'] = sid
        if project:
            e['CLAUDE_LANES_PROJECT'] = project
        elif project is None:
            # NIS-1: the wrappers default the project to utility-portal-azure-demo; an EMPTY value
            # turns that default off, so these tests still reach lanes.py's own fallback.
            e['CLAUDE_LANES_PROJECT'] = ''
        # project='' leaves the variable unset: the wrappers' default applies.
        e.update(extra)
        return e

    def session(self, sid, name, cwd=None, live=True, proc_start=None, transcript=True, as_claude=False,
                filename=None):
        """A ~/.claude/sessions entry. live: backed by a running process with its real start time.
        as_claude: that process's executable is named `claude`, like a real session's."""
        cwd = cwd or os.path.join(self.tmp.name, 'cwd-' + name)
        os.makedirs(cwd, exist_ok=True)
        if live:
            exe = 'sleep'
            if as_claude:
                d = os.path.join(self.tmp.name, 'bin-' + name)
                os.makedirs(d, exist_ok=True)
                exe = os.path.join(d, 'claude')
                os.symlink('/bin/sleep', exe)   # a COPY of a system binary is killed by macOS; ps shows the link's name
            p = subprocess.Popen([exe, '300'])
            self.procs.append(p)
            pid = p.pid
            start = proc_start if proc_start is not None else lanes.utc_start_of(pid)
        else:
            p = subprocess.Popen(['true'])
            p.wait()
            pid, start = p.pid, proc_start or 'Mon Jan  1 00:00:00 2024'
        rec = {'pid': pid, 'sessionId': sid, 'cwd': cwd, 'name': name, 'kind': 'interactive'}
        if start:
            rec['procStart'] = start
        with open(os.path.join(self.sessions, filename or '%d.json' % pid), 'w') as f:
            json.dump(rec, f)
        if transcript:
            d = os.path.join(self.projects, cwd.replace('/', '-'))
            os.makedirs(d, exist_ok=True)
            open(os.path.join(d, sid + '.jsonl'), 'w').close()
        return rec

    def rename(self, rec, name, **fields):
        """What /rename does: the live entry's name changes; the roster's copy does not."""
        path = os.path.join(self.sessions, '%d.json' % rec['pid'])
        with open(path) as f:
            r = json.load(f)
        r.update(fields, name=name)
        with open(path, 'w') as f:
            json.dump(r, f)

    def kill(self, rec):
        for p in self.procs:
            if p.pid == rec['pid']:
                p.kill()
                p.wait()

    def roster(self, project='proj'):
        with open(os.path.join(self.data, project, 'lanes.json')) as f:
            return json.load(f)

    def log(self, project='proj'):
        with open(os.path.join(self.data, project, 'lanes.log')) as f:
            return [json.loads(line) for line in f]

    def close(self):
        for p in self.procs:
            p.kill()
            p.wait()
        self.tmp.cleanup()


def run(cmd, env, *args, cwd=None):
    return subprocess.run([cmd, *args], env=env, capture_output=True, text=True, cwd=cwd)


class ClaimTests(unittest.TestCase):
    def setUp(self):
        self.e = Env()

    def tearDown(self):
        self.e.close()

    def test_claim_records_this_sessions_name_id_and_cwd_and_logs_it(self):
        s = self.e.session('sid-a', 'kassandra-v2-aa')
        r = run(CLAIM, self.e.env('sid-a'), 'Platform')
        self.assertEqual(r.returncode, 0, r.stderr)
        entry = self.e.roster()['lanes']['Platform']
        self.assertEqual((entry['name'], entry['session_id'], entry['cwd']), ('kassandra-v2-aa', 'sid-a', s['cwd']))
        self.assertIn('since', entry)
        log = self.e.log()
        self.assertEqual([(x['action'], x['lane'], x['session_id'], x['replaced']) for x in log],
                         [('claim', 'Platform', 'sid-a', None)])

    def test_a_successors_claim_replaces_the_entry_and_the_log_keeps_the_previous_holder(self):
        self.e.session('sid-a', 'old')
        self.e.session('sid-b', 'new')
        run(CLAIM, self.e.env('sid-a'), 'Engine')
        r = run(CLAIM, self.e.env('sid-b'), 'Engine')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('was old (session sid-a)', r.stdout)
        self.assertEqual(self.e.roster()['lanes']['Engine']['session_id'], 'sid-b')
        self.assertEqual(self.e.log()[-1]['replaced']['session_id'], 'sid-a')

    def test_lane_names_match_without_regard_to_case(self):
        self.e.session('sid-a', 'a')
        self.e.session('sid-b', 'b')
        run(CLAIM, self.e.env('sid-a'), 'Platform')
        run(CLAIM, self.e.env('sid-b'), 'platform')
        self.assertEqual(list(self.e.roster()['lanes']), ['Platform'])
        self.assertEqual(self.e.roster()['lanes']['Platform']['session_id'], 'sid-b')

    def test_claim_refuses_without_a_session_id(self):
        r = run(CLAIM, self.e.env(None), 'Platform')
        self.assertEqual(r.returncode, 1)
        self.assertIn('CLAUDE_CODE_SESSION_ID is not set', r.stderr)
        self.assertFalse(os.path.exists(os.path.join(self.e.data, 'proj', 'lanes.json')))

    def test_claim_refuses_a_session_that_is_not_live(self):
        self.e.session('sid-dead', 'gone', live=False)
        r = run(CLAIM, self.e.env('sid-dead'), 'Platform')
        self.assertEqual(r.returncode, 1)
        self.assertIn('not a live entry', r.stderr)
        self.assertFalse(os.path.exists(os.path.join(self.e.data, 'proj', 'lanes.json')))

    def test_claim_refuses_a_reused_pid(self):
        # the pid is alive, but its start time is not the session's: someone else's process
        self.e.session('sid-r', 'reused', proc_start='Mon Jan  1 00:00:00 2024')
        r = run(CLAIM, self.e.env('sid-r'), 'Platform')
        self.assertEqual(r.returncode, 1)
        self.assertIn('not a live entry', r.stderr)

    def test_an_unreadable_roster_is_never_overwritten(self):
        self.e.session('sid-a', 'a')
        d = os.path.join(self.e.data, 'proj')
        os.makedirs(d)
        with open(os.path.join(d, 'lanes.json'), 'w') as f:
            f.write('{"lanes": {"UI": {"session_id": "x"')   # torn
        r = run(CLAIM, self.e.env('sid-a'), 'Platform')
        self.assertEqual(r.returncode, 1)
        self.assertIn('cannot read', r.stderr)
        with open(os.path.join(d, 'lanes.json')) as f:
            self.assertEqual(f.read(), '{"lanes": {"UI": {"session_id": "x"')

    def test_release_drops_only_your_own_entry_unless_forced(self):
        self.e.session('sid-a', 'a')
        self.e.session('sid-b', 'b')
        run(CLAIM, self.e.env('sid-a'), 'Data')
        r = run(CLAIM, self.e.env('sid-b'), '--release', 'Data')
        self.assertEqual(r.returncode, 1)
        self.assertIn('held by a (session sid-a)', r.stderr)
        self.assertIn('Data', self.e.roster()['lanes'])
        r = run(CLAIM, self.e.env('sid-a'), '--release', 'Data')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertNotIn('Data', self.e.roster()['lanes'])
        run(CLAIM, self.e.env('sid-a'), 'Data')
        r = run(CLAIM, self.e.env('sid-b'), '--release', 'Data', '--force')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertTrue(self.e.log()[-1]['forced'])

    def test_concurrent_claims_on_different_lanes_both_survive(self):
        lanes_ = ['L%d' % i for i in range(8)]
        for i, _ in enumerate(lanes_):
            self.e.session('sid-%d' % i, 'n%d' % i)
        procs = [subprocess.Popen([CLAIM, lane], env=self.e.env('sid-%d' % i), stdout=subprocess.DEVNULL)
                 for i, lane in enumerate(lanes_)]
        for p in procs:
            p.wait()
        self.assertEqual(sorted(self.e.roster()['lanes']), lanes_)
        self.assertEqual(len(self.e.log()), 8)

    def test_the_wrappers_default_to_this_projects_roster(self):
        # NIS-1 addition (a): a terminal run with no CLAUDE_LANES_PROJECT reads the same roster as the agents.
        self.e.session('sid-a', 'a')
        r = run(CLAIM, self.e.env('sid-a', project=''), 'UI')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('UI', self.e.roster('utility-portal-azure-demo')['lanes'])
        r = run(RESUME, self.e.env(project=''), 'UI', '--print')
        self.assertIn('session sid-a is already running', r.stdout + r.stderr)   # found UI in that roster

    def test_the_project_defaults_to_the_main_checkouts_name_even_from_a_worktree(self):
        repo = os.path.join(self.e.tmp.name, 'myproj')
        subprocess.run(['git', 'init', '-q', repo], check=True)
        subprocess.run(['git', '-C', repo, '-c', 'user.email=t@t', '-c', 'user.name=t',
                        'commit', '-q', '--allow-empty', '-m', 'x'], check=True)
        wt = os.path.join(self.e.tmp.name, 'wt')
        subprocess.run(['git', '-C', repo, 'worktree', 'add', '-q', wt], check=True)
        # the SESSION lives in the worktree; its shell has wandered into ANOTHER repo (round-1 F7)
        other = os.path.join(self.e.tmp.name, 'otherrepo')
        subprocess.run(['git', 'init', '-q', other], check=True)
        self.e.session('sid-a', 'a', cwd=wt)
        r = run(CLAIM, self.e.env('sid-a', project=None), 'UI', cwd=other)
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('UI', self.e.roster('myproj')['lanes'])
        self.assertFalse(os.path.exists(os.path.join(self.e.data, 'otherrepo')))


    def test_a_doubtful_leftover_entry_does_not_hide_a_live_one(self):
        # a leftover entry for the same session, no procStart, pid alive (reused), sorted FIRST
        self.e.session('sid-a', 'a')
        self.e.session('sid-a', 'a', proc_start='', filename='0.json')
        r = run(CLAIM, self.e.env('sid-a'), 'Platform')
        self.assertEqual(r.returncode, 0, r.stderr)

    def test_flags_that_mean_nothing_are_refused(self):
        self.e.session('sid-a', 'a')
        r = run(CLAIM, self.e.env('sid-a'), 'UI', '--force')
        self.assertEqual(r.returncode, 1)
        self.assertIn('usage', r.stderr)
        self.assertFalse(os.path.exists(os.path.join(self.e.data, 'proj', 'lanes.json')))


class ResumeTests(unittest.TestCase):
    def setUp(self):
        self.e = Env()

    def tearDown(self):
        self.e.close()

    def claimed(self, lane, sid, name, **kw):
        rec = self.e.session(sid, name, **kw)
        r = run(CLAIM, self.e.env(sid), lane)
        self.assertEqual(r.returncode, 0, r.stderr)
        return rec

    def test_a_crashed_sessions_lane_is_resumed_in_its_own_directory(self):
        rec = self.claimed('Engine', 'sid-e', 'eng')
        self.e.kill(rec)   # VS Code crashed; the session file is left behind
        r = run(RESUME, self.e.env(), 'engine')
        self.assertEqual(r.returncode, 0, r.stderr)
        with open(self.e.called) as f:
            called = f.read()
        self.assertIn('CWD=' + os.path.realpath(rec['cwd']), called)
        self.assertIn('ARGS=--resume sid-e', called)

    def test_a_live_session_is_never_resumed_a_second_time(self):
        self.claimed('Engine', 'sid-e', 'eng')
        r = run(RESUME, self.e.env(), 'Engine')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('already running', r.stdout)
        self.assertFalse(os.path.exists(self.e.called))

    def test_a_reused_pid_does_not_make_a_dead_session_look_live(self):
        rec = self.claimed('UI', 'sid-u', 'ui')
        # rewrite its entry: same pid (alive), but a start time that is not this process's
        p = os.path.join(self.e.sessions, '%d.json' % rec['pid'])
        with open(p) as f:
            j = json.load(f)
        j['procStart'] = 'Mon Jan  1 00:00:00 2024'
        with open(p, 'w') as f:
            json.dump(j, f)
        r = run(RESUME, self.e.env(), 'UI')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertTrue(os.path.exists(self.e.called))

    def test_an_unverifiable_live_pid_refuses_rather_than_risk_a_second_copy(self):
        rec = self.claimed('UI', 'sid-u', 'ui')
        p = os.path.join(self.e.sessions, '%d.json' % rec['pid'])
        with open(p) as f:
            j = json.load(f)
        del j['procStart']
        with open(p, 'w') as f:
            json.dump(j, f)
        r = run(RESUME, self.e.env(), 'UI')
        self.assertEqual(r.returncode, 1)
        self.assertIn('no procStart', r.stderr)
        self.assertFalse(os.path.exists(self.e.called))

    def test_force_never_resumes_a_session_that_is_PROVEN_live(self):
        self.claimed('Engine', 'sid-e', 'eng')
        r = run(RESUME, self.e.env(), 'Engine', '--force')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('already running', r.stdout)
        self.assertFalse(os.path.exists(self.e.called))

    def test_force_resumes_only_the_unsure_case(self):
        rec = self.claimed('UI', 'sid-u', 'ui')
        p = os.path.join(self.e.sessions, '%d.json' % rec['pid'])
        with open(p) as f:
            j = json.load(f)
        del j['procStart']
        with open(p, 'w') as f:
            json.dump(j, f)
        r = run(RESUME, self.e.env(), 'UI', '--force')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertTrue(os.path.exists(self.e.called))

    def test_a_procStart_format_change_on_a_live_claude_reads_unsure_not_dead(self):
        # a real claude process whose entry's procStart no longer matches ps (e.g. a new format)
        self.e.session('sid-c', 'c', as_claude=True, proc_start='2026-09-27T13:46:48Z')
        d = os.path.join(self.e.data, 'proj')
        os.makedirs(d, exist_ok=True)
        cwd = os.path.join(self.e.tmp.name, 'cwd-c')
        with open(os.path.join(d, 'lanes.json'), 'w') as f:
            json.dump({'v': 1, 'project': 'proj', 'lanes': {'Engine': {
                'name': 'c', 'session_id': 'sid-c', 'cwd': cwd, 'since': 'x'}}}, f)
        r = run(RESUME, self.e.env(), 'Engine')
        self.assertEqual(r.returncode, 1)
        self.assertIn('live claude process', r.stderr)
        self.assertFalse(os.path.exists(self.e.called))
        r = run(RESUME, self.e.env(), '--all')
        self.assertNotIn('--resume sid-c', r.stdout)

    def test_all_prints_ONE_line_per_session_even_when_it_holds_two_lanes(self):
        rec = self.claimed('Coordinator', 'sid-k', 'coord')
        run(CLAIM, self.e.env('sid-k'), 'Platform')
        self.e.kill(rec)
        r = run(RESUME, self.e.env(), '--all')
        self.assertEqual(r.stdout.count('--resume sid-k'), 1, r.stdout)
        self.assertIn('# Coordinator, Platform', r.stdout)
        self.assertIn('nothing has been started', r.stdout)

    def test_all_names_a_session_whose_directory_is_gone(self):
        rec = self.claimed('Data', 'sid-d', 'data')
        self.e.kill(rec)
        shutil.rmtree(rec['cwd'])
        r = run(RESUME, self.e.env(), '--all')
        self.assertIn('# Data: the session\'s directory', r.stdout)
        self.assertNotIn('--resume sid-d', r.stdout)

    def test_flags_that_mean_nothing_are_refused(self):
        self.claimed('Algo', 'sid-g', 'algo')
        for args in (['--all', '--print'], ['--all', '--force'], ['--print']):
            r = run(RESUME, self.e.env(), *args)
            self.assertEqual(r.returncode, 1, args)
            self.assertIn('usage', r.stderr)

    def test_the_listing_shows_each_sessions_cards_from_its_badge(self):
        self.claimed('Platform', 'sid-p', 'plat')
        with open(os.path.join(self.e.status, 'sid-p'), 'w') as f:
            f.write('TASK-503\nTASK-557\n')
        r = run(RESUME, self.e.env())
        self.assertIn('cards: TASK-503, TASK-557', r.stdout)

    def test_no_transcript_refuses(self):
        rec = self.claimed('Data', 'sid-d', 'data', transcript=False)
        self.e.kill(rec)
        r = run(RESUME, self.e.env(), 'Data')
        self.assertEqual(r.returncode, 1)
        self.assertIn('no transcript', r.stderr)
        self.assertFalse(os.path.exists(self.e.called))

    def test_print_only_prints_the_command_and_starts_nothing(self):
        rec = self.claimed('Algo', 'sid-g', 'algo')
        self.e.kill(rec)
        r = run(RESUME, self.e.env(), 'Algo', '--print')
        self.assertEqual(r.stdout.strip(), "cd '%s' && %s --resume sid-g" % (rec['cwd'], self.e.claude))
        self.assertFalse(os.path.exists(self.e.called))

    def test_an_unknown_lane_names_the_lanes_there_are(self):
        self.claimed('Algo', 'sid-g', 'algo')
        r = run(RESUME, self.e.env(), 'Nope')
        self.assertEqual(r.returncode, 1)
        self.assertIn('lanes: Algo', r.stderr)

    def test_all_prints_a_command_for_each_lane_that_is_not_running(self):
        dead = self.claimed('Engine', 'sid-e', 'eng')
        self.claimed('UI', 'sid-u', 'ui')
        self.e.kill(dead)
        r = run(RESUME, self.e.env(), '--all')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('--resume sid-e    # Engine', r.stdout)
        self.assertIn('# UI: already running', r.stdout)
        self.assertNotIn('--resume sid-u', r.stdout)
        self.assertFalse(os.path.exists(self.e.called))

    def test_outside_a_repo_the_only_roster_is_used_and_several_need_a_choice(self):
        rec = self.claimed('Engine', 'sid-e', 'eng')
        self.e.kill(rec)
        home = self.e.tmp.name   # not a git checkout
        r = run(RESUME, self.e.env(project=None, GIT_CEILING_DIRECTORIES=home), 'Engine', '--print', cwd=home)
        self.assertEqual(r.returncode, 0, r.stderr)
        os.makedirs(os.path.join(self.e.data, 'other'))
        with open(os.path.join(self.e.data, 'other', 'lanes.json'), 'w') as f:
            json.dump({'v': 1, 'project': 'other', 'lanes': {}}, f)
        r = run(RESUME, self.e.env(project=None, GIT_CEILING_DIRECTORIES=home), 'Engine', cwd=home)
        self.assertEqual(r.returncode, 1)
        self.assertIn('pass --project', r.stderr)
        r = run(RESUME, self.e.env(project=None, GIT_CEILING_DIRECTORIES=home), 'Engine', '--print',
                '--project', 'proj', cwd=home)
        self.assertEqual(r.returncode, 0, r.stderr)

    def test_the_roster_listing_shows_who_is_live(self):
        dead = self.claimed('Engine', 'sid-e', 'eng')
        self.claimed('UI', 'sid-u', 'ui')
        self.e.kill(dead)
        r = run(RESUME, self.e.env())
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertRegex(r.stdout, r'Engine\s+eng\s+sid-e .*\[not running\]')
        self.assertRegex(r.stdout, r'UI\s+ui\s+sid-u .*\[LIVE pid \d+\]')


class HistoryTests(unittest.TestCase):
    """claude-lane --history (TASK-651): a view over lanes.log, newest first per lane."""
    def setUp(self):
        self.e = Env()

    def tearDown(self):
        self.e.close()

    def claim(self, lane, sid):
        r = run(CLAIM, self.e.env(sid), lane)
        self.assertEqual(r.returncode, 0, r.stderr)

    def history(self, *args):
        return run(CLAIM, self.e.env(), '--history', *args)

    def block(self, out, lane):
        """The lines of one lane's section."""
        lines, on = [], False
        for line in out.splitlines():
            if not line.startswith(' '):
                on = line == lane
                continue
            if on:
                lines.append(line)
        return lines

    def test_newest_first_the_current_holder_on_top_and_until_is_the_successors_claim(self):
        old = self.e.session('sid-old', 'old')
        self.e.session('sid-new', 'new')
        self.claim('Data', 'sid-old')
        time.sleep(1.1)
        self.claim('Data', 'sid-new')
        self.e.kill(old)
        r = self.history()
        self.assertEqual(r.returncode, 0, r.stderr)
        b = self.block(r.stdout, 'Data')
        heads = [x for x in b if not x.startswith('      ')]
        self.assertEqual([h.split()[0] for h in heads], ['new', 'old'])
        self.assertRegex(heads[0], r'-> now\s+current\s+\[LIVE pid \d+\]')
        self.assertIn('replaced', heads[1])
        new_from = heads[0].split()[2] + ' ' + heads[0].split()[3]
        self.assertIn('-> ' + new_from, heads[1])   # the old tenure ends when the new one starts
        self.assertIn('resume: resume-lane Data', r.stdout)

    def test_a_release_ends_the_tenure_as_released(self):
        a = self.e.session('sid-a', 'a')
        self.claim('UI', 'sid-a')
        run(CLAIM, self.e.env('sid-a'), '--release', 'UI')
        self.e.kill(a)
        b = self.block(self.history().stdout, 'UI')
        self.assertIn('released', b[0])
        self.assertNotIn('current', b[0])

    def test_repeated_claims_by_one_session_are_one_tenure_from_the_first(self):
        self.e.session('sid-a', 'a')
        self.claim('Platform', 'sid-a')
        with open(os.path.join(self.e.data, 'proj', 'lanes.log')) as f:
            first = json.loads(f.readline())['at']
        time.sleep(1.1)
        self.claim('platform', 'sid-a')
        heads = [x for x in self.block(self.history().stdout, 'Platform') if not x.startswith('      ')]
        self.assertEqual(len(heads), 1)
        self.assertIn(first.replace('T', ' ')[:16], heads[0])

    def test_a_past_holder_gets_a_resume_command_with_the_retired_note_and_its_transcript(self):
        old = self.e.session('sid-old', 'old')
        self.e.session('sid-new', 'new')
        self.claim('Engine', 'sid-old')
        self.claim('Engine', 'sid-new')
        self.e.kill(old)
        out = self.history('engine').stdout
        self.assertIn('a PAST holder: tell it first that it no longer holds Engine', out)
        self.assertIn('--resume sid-old', out)
        self.assertIn(os.path.join(self.e.projects, os.path.join(self.e.tmp.name, 'cwd-old').replace('/', '-'),
                                   'sid-old.jsonl'), out)
        self.assertFalse(os.path.exists(self.e.called))   # a view: nothing is started

    def test_a_past_holder_that_is_still_running_gets_no_resume_command(self):
        self.e.session('sid-old', 'old')
        self.e.session('sid-new', 'new')
        self.claim('Engine', 'sid-old')
        self.claim('Engine', 'sid-new')
        out = self.history('Engine').stdout
        self.assertIn('still running', out)
        self.assertNotIn('--resume sid-old', out)

    def test_a_missing_transcript_is_named(self):
        old = self.e.session('sid-old', 'old', transcript=False)
        self.e.session('sid-new', 'new')
        self.claim('Algo', 'sid-old')
        self.claim('Algo', 'sid-new')
        self.e.kill(old)
        out = self.history('Algo').stdout
        self.assertIn('transcript: none found', out)
        self.assertNotIn('--resume sid-old', out)

    def test_one_lane_only_and_an_unknown_lane_names_the_lanes(self):
        self.e.session('sid-a', 'a')
        self.claim('UI', 'sid-a')
        self.claim('Data', 'sid-a')
        r = self.history('ui')
        self.assertIn('\nUI\n', r.stdout)
        self.assertNotIn('\nData\n', r.stdout)
        r = self.history('Nope')
        self.assertEqual(r.returncode, 1)
        self.assertIn('lanes: Data, UI', r.stderr)

    def test_an_unreadable_line_is_left_out_and_counted(self):
        self.e.session('sid-a', 'a')
        self.claim('UI', 'sid-a')
        with open(os.path.join(self.e.data, 'proj', 'lanes.log'), 'a') as f:
            f.write('{"action": "claim", "lane": "UI"')   # torn
        r = self.history()
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('1 line(s) of the log could not be read', r.stdout)
        self.assertIn('current', r.stdout)

    def test_no_log_is_no_history(self):
        os.makedirs(os.path.join(self.e.data, 'proj'))
        r = self.history()
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('no lane history yet', r.stdout)

    # -- fixtures with EXPLICIT times (review F7): minutes apart, so a boundary off by one record fails
    def write(self, log=None, lanes=None, raw_tail=''):
        d = os.path.join(self.e.data, 'proj')
        os.makedirs(d, exist_ok=True)
        if log is not None:
            with open(os.path.join(d, 'lanes.log'), 'w') as f:
                for r in log:
                    f.write(json.dumps(r) + '\n')
                f.write(raw_tail)
        if lanes is not None:
            with open(os.path.join(d, 'lanes.json'), 'w') as f:
                json.dump({'v': 1, 'project': 'proj', 'lanes': lanes}, f)

    def rec(self, action, lane, sid, hhmm, **kw):
        cwd = os.path.join(self.e.tmp.name, 'cwd-' + sid)
        return dict(action=action, lane=lane, session_id=sid, name='n-' + sid, cwd=cwd,
                    at='2026-09-27T%s:00-04:00' % hhmm, **kw)

    def dead(self, sid):
        """A session that is not running but has a transcript and a directory."""
        rec = self.e.session(sid, 'n-' + sid, cwd=os.path.join(self.e.tmp.name, 'cwd-' + sid))
        self.e.kill(rec)

    def entry(self, sid, since='12:00'):
        return {'name': 'n-' + sid, 'session_id': sid, 'cwd': os.path.join(self.e.tmp.name, 'cwd-' + sid),
                'since': '2026-09-27T%s:00-04:00' % since}

    def test_exact_boundaries_from_the_first_claim_until_the_successors(self):
        for sid in ('A', 'B'):
            self.dead(sid)
        self.write(log=[self.rec('claim', 'UI', 'A', '10:00'), self.rec('claim', 'UI', 'A', '10:30'),
                        self.rec('claim', 'UI', 'B', '11:00')], lanes={'UI': self.entry('B', '11:00')})
        heads = [x for x in self.block(self.history().stdout, 'UI') if not x.startswith('      ')]
        self.assertIn('2026-09-27 11:00 -> now', heads[0])
        self.assertIn('2026-09-27 10:00 -> 2026-09-27 11:00', heads[1])

    def test_a_session_that_took_its_lane_back_is_never_called_retired(self):
        # review F1: A -> B -> A; A is the current holder and must not get a PAST-holder line
        for sid in ('A', 'B'):
            self.dead(sid)
        self.write(log=[self.rec('claim', 'Engine', 'A', '10:00'), self.rec('claim', 'Engine', 'B', '11:00'),
                        self.rec('claim', 'Engine', 'A', '12:00')], lanes={'Engine': self.entry('A')})
        out = self.history().stdout
        self.assertNotIn('--resume A', out)
        self.assertEqual(out.count('resume: resume-lane Engine'), 2)   # both of A's tenures
        self.assertIn('--resume B', out)

    def test_one_past_session_gets_ONE_resume_command_however_many_lanes_it_held(self):
        for sid in ('A', 'B', 'C'):
            self.dead(sid)
        self.write(log=[self.rec('claim', 'Data', 'A', '10:00'), self.rec('claim', 'UI', 'A', '10:05'),
                        self.rec('claim', 'Data', 'B', '11:00'), self.rec('claim', 'UI', 'C', '11:05')],
                   lanes={'Data': self.entry('B'), 'UI': self.entry('C')})
        out = self.history().stdout
        self.assertEqual(out.count('--resume A'), 1, out)
        self.assertIn('see its line under Data', out)

    def test_a_broken_lanes_json_does_not_hide_the_history(self):
        self.dead('A')
        self.write(log=[self.rec('claim', 'UI', 'A', '10:00')])
        with open(os.path.join(self.e.data, 'proj', 'lanes.json'), 'w') as f:
            f.write('{"lanes": {')
        r = self.history()
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn('the current holders are unknown', r.stdout)
        self.assertIn('n-A', r.stdout)

    def test_the_current_holder_heads_its_lane_even_if_its_claim_line_was_lost(self):
        for sid in ('A', 'B'):
            self.dead(sid)
        self.write(log=[self.rec('claim', 'UI', 'A', '10:00')], lanes={'UI': self.entry('B', '11:00')})
        heads = [x for x in self.block(self.history().stdout, 'UI') if not x.startswith('      ')]
        self.assertTrue(heads[0].split()[0] == 'n-B' and 'current' in heads[0], heads)
        self.assertIn('its claim is not in the log', heads[0])

    def test_a_claim_after_a_torn_line_is_not_swallowed_by_it(self):
        self.e.session('sid-a', 'a')
        self.write(log=[], raw_tail='{"action": "claim", "lane": "UI"')   # torn, no newline
        self.claim('UI', 'sid-a')
        out = self.history().stdout
        self.assertIn('1 line(s) of the log could not be read', out)
        self.assertRegex(out, r'a\s+sid-a .*current')
        self.assertNotIn('its claim is not in the log', out)   # the claim itself survived, not only lanes.json

    def test_a_past_holder_whose_directory_is_gone_gets_no_resume_command(self):
        for sid in ('A', 'B'):
            self.dead(sid)
        shutil.rmtree(os.path.join(self.e.tmp.name, 'cwd-A'))
        self.write(log=[self.rec('claim', 'UI', 'A', '10:00'), self.rec('claim', 'UI', 'B', '11:00')],
                   lanes={'UI': self.entry('B')})
        out = self.history().stdout
        self.assertIn('cannot resume: its directory', out)
        self.assertNotIn('--resume A', out)

    def test_a_forced_release_says_who_released_it(self):
        self.dead('A')
        self.write(log=[self.rec('claim', 'Engine', 'A', '10:00'),
                        self.rec('release', 'Engine', 'A', '10:30', forced=True, by_session='K')], lanes={})
        self.assertIn('released by K (forced)', self.history().stdout)

    def test_history_refuses_release_flags(self):
        r = run(CLAIM, self.e.env(), '--history', '--release', 'UI')
        self.assertEqual(r.returncode, 1)
        self.assertIn('usage', r.stderr)


class RenameTests(unittest.TestCase):
    """TASK-659: after a /rename the claim-time name is a dead address; show the current one."""
    def setUp(self):
        self.e = Env()

    def tearDown(self):
        self.e.close()

    def claimed(self, lane, sid, name, **kw):
        rec = self.e.session(sid, name, **kw)
        r = run(CLAIM, self.e.env(sid), lane)
        self.assertEqual(r.returncode, 0, r.stderr)
        return rec

    def test_display_name(self):
        self.assertEqual(lanes.display_name('kassandra-v2-47', {'name': 'Data - 47'}),
                         'Data - 47 (claimed as kassandra-v2-47)')
        self.assertEqual(lanes.display_name('a', {'name': 'a'}), 'a')
        self.assertEqual(lanes.display_name('a', None), 'a')
        self.assertEqual(lanes.display_name('a', {'name': ''}), 'a')   # an entry without a name
        self.assertEqual(lanes.display_name('', {'name': 'b'}), 'b (claimed as ?)')
        self.assertEqual(lanes.display_name(None, None), '?')

    def test_the_listing_shows_a_live_sessions_current_name_and_the_claimed_one_beside_it(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47')
        self.claimed('UI', 'sid-u', 'kassandra-v2-77')
        self.e.rename(rec, 'Data - 47')
        out = run(CLAIM, self.e.env()).stdout
        self.assertRegex(out, r'Data\s+Data - 47 \(claimed as kassandra-v2-47\)\s+sid-d .*\[LIVE pid \d+\]')
        self.assertRegex(out, r'UI\s+kassandra-v2-77\s+sid-u ')
        self.assertNotIn('claimed as kassandra-v2-77', out)
        # resume-lane prints the same listing
        self.assertIn('Data - 47 (claimed as kassandra-v2-47)', run(RESUME, self.e.env()).stdout)

    def test_a_session_that_is_not_running_shows_its_claimed_name_only(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47')
        self.e.rename(rec, 'Data - 47')   # its leftover entry names it, but the pid is dead
        self.e.kill(rec)
        out = run(CLAIM, self.e.env()).stdout
        self.assertRegex(out, r'Data\s+kassandra-v2-47\s+sid-d .*\[not running\]')
        self.assertNotIn('Data - 47', out)

    def test_an_unsure_entry_does_not_lend_its_name(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47', as_claude=True)
        self.e.rename(rec, 'Data - 47', procStart='Mon Jan  1 00:00:00 2024')   # start time no longer matches
        for out in (run(CLAIM, self.e.env()).stdout, run(CLAIM, self.e.env(), '--history', 'Data').stdout):
            self.assertIn('[UNSURE', out)
            self.assertNotIn('Data - 47', out)

    def test_history_columns_line_up_when_a_name_is_long(self):
        self.claimed('Engine', 'sid-old', 'kassandra-v2-11')
        new = self.claimed('Engine', 'sid-new', 'kassandra-v2-45')
        self.e.rename(new, 'Engine - 45')
        heads = [x for x in run(CLAIM, self.e.env(), '--history', 'Engine').stdout.splitlines()
                 if x.startswith('  ') and not x.startswith('      ')]
        self.assertEqual(len(heads), 2)
        self.assertEqual(heads[0].index('sid-new'), heads[1].index('sid-old'))

    def test_claim_and_release_messages_name_the_holder_by_its_current_name(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47')
        self.e.rename(rec, 'Data - 47')
        self.e.session('sid-x', 'other')
        r = run(CLAIM, self.e.env('sid-x'), '--release', 'Data')
        self.assertEqual(r.returncode, 1)
        self.assertIn('held by Data - 47 (claimed as kassandra-v2-47) (session sid-d)', r.stderr)
        r = run(CLAIM, self.e.env('sid-x'), 'Data')
        self.assertIn('was Data - 47 (claimed as kassandra-v2-47) (session sid-d)', r.stdout)

    def test_history_shows_a_live_sessions_current_name(self):
        old = self.claimed('Engine', 'sid-old', 'kassandra-v2-11')
        new = self.claimed('Engine', 'sid-new', 'kassandra-v2-45')
        self.e.rename(new, 'Engine - 45')
        self.e.rename(old, 'Old Engine')   # a past holder still running: its current name too
        out = run(CLAIM, self.e.env(), '--history', 'Engine').stdout
        self.assertRegex(out, r'Engine - 45 \(claimed as kassandra-v2-45\)\s+sid-new')
        self.assertRegex(out, r'Old Engine \(claimed as kassandra-v2-11\)\s+sid-old')

    def test_a_reclaim_after_a_rename_refreshes_the_roster_and_the_tenure(self):
        rec = self.claimed('Platform', 'sid-p', 'kassandra-v2-8e')
        self.e.rename(rec, 'Platform - 8e')
        self.assertEqual(run(CLAIM, self.e.env('sid-p'), 'Platform').returncode, 0)
        self.assertEqual(self.e.roster()['lanes']['Platform']['name'], 'Platform - 8e')
        self.e.kill(rec)   # not running: only the recorded names are left to show
        listing = run(CLAIM, self.e.env()).stdout
        self.assertRegex(listing, r'Platform\s+Platform - 8e\s+sid-p ')
        hist = run(CLAIM, self.e.env(), '--history', 'Platform').stdout
        heads = [x for x in hist.splitlines() if x.startswith('  ') and not x.startswith('      ')]
        self.assertEqual(len(heads), 1)   # still one tenure
        self.assertTrue(heads[0].strip().startswith('Platform - 8e '), heads[0])


class HolderTests(unittest.TestCase):
    """TASK-558: `claude-lane --holder <Lane> [--json]`, which the stocker-pickup skill reads."""
    def setUp(self):
        self.e = Env()

    def tearDown(self):
        self.e.close()

    def claimed(self, lane, sid, name, **kw):
        rec = self.e.session(sid, name, **kw)
        r = run(CLAIM, self.e.env(sid), lane)
        self.assertEqual(r.returncode, 0, r.stderr)
        return rec

    def holder(self, *args, sid=None):
        r = run(CLAIM, self.e.env(sid), '--holder', *args)
        self.assertEqual(r.returncode, 0, r.stderr)
        return r.stdout

    def test_a_live_holder_is_addressed_by_its_current_name(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47')
        self.claimed('UI', 'sid-u', 'kassandra-v2-77')
        self.e.rename(rec, 'Data - 47')
        with open(os.path.join(self.e.status, 'sid-d'), 'w') as f:
            f.write('TASK-1\nTASK-2\n')
        j = json.loads(self.holder('data', '--json'))   # lane matched without regard to case
        self.assertEqual(j['lane'], 'Data')
        self.assertEqual(j['state'], 'live')
        self.assertEqual(j['address'], 'Data - 47')
        self.assertEqual(j['claimed_name'], 'kassandra-v2-47')
        self.assertEqual(j['name'], 'Data - 47 (claimed as kassandra-v2-47)')
        self.assertEqual(j['session_id'], 'sid-d')
        self.assertEqual(j['pid'], rec['pid'])
        self.assertEqual(j['cards'], ['TASK-1', 'TASK-2'])
        self.assertTrue(j['transcript'].endswith('sid-d.jsonl'))
        self.assertFalse(j['is_me'])
        self.assertRegex(self.holder('Data'), r'^Data: Data - 47 \(claimed as kassandra-v2-47\) \(session sid-d\) '
                                              r'LIVE pid \d+; cards: TASK-1, TASK-2$')

    def test_is_me_when_this_session_holds_it(self):
        self.claimed('UI', 'sid-u', 'ui')
        self.assertTrue(json.loads(self.holder('UI', '--json', sid='sid-u'))['is_me'])
        self.assertIn('; this session', self.holder('UI', sid='sid-u'))

    def test_a_dead_holder_reads_not_running_with_its_claimed_name_and_no_address_from_a_leftover(self):
        rec = self.claimed('Engine', 'sid-e', 'eng')
        self.e.rename(rec, 'renamed-before-it-died')
        self.e.kill(rec)
        j = json.loads(self.holder('Engine', '--json'))
        self.assertEqual(j['state'], 'not-running')
        self.assertEqual(j['address'], 'eng')
        self.assertIsNone(j['pid'])

    def test_an_unsure_holder_reads_unsure_and_lends_no_name(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47', as_claude=True)
        self.e.rename(rec, 'Data - 47', procStart='Mon Jan  1 00:00:00 2024')
        j = json.loads(self.holder('Data', '--json'))
        self.assertEqual(j['state'], 'unsure')
        self.assertEqual(j['address'], 'kassandra-v2-47')
        self.assertTrue(j['doubt'])

    def test_an_unreadable_session_entry_reads_unsure_not_a_crash(self):
        rec = self.claimed('Data', 'sid-d', 'kassandra-v2-47')
        self.e.kill(rec)
        torn = self.e.session('sid-other', 'other', as_claude=True)
        with open(os.path.join(self.e.sessions, '%d.json' % torn['pid']), 'w') as f:
            f.write('{"pid": ')   # torn mid-write: sid-d can be proven neither live nor gone
        j = json.loads(self.holder('Data', '--json'))
        self.assertEqual((j['state'], j['pid'], j['address']), ('unsure', None, 'kassandra-v2-47'))
        self.assertIn('UNSURE', self.holder('Data'))

    def test_a_vacant_lane_is_an_answer_that_lists_the_lanes_there_are(self):
        self.claimed('UI', 'sid-u', 'ui')
        r = run(CLAIM, self.e.env('sid-u'), '--release', 'UI')
        self.assertEqual(r.returncode, 0, r.stderr)
        self.claimed('Data', 'sid-d', 'd')
        j = json.loads(self.holder('UI', '--json'))
        self.assertEqual((j['state'], j['lanes']), ('vacant', ['Data']))
        self.assertEqual(set(j), set(json.loads(self.holder('Data', '--json'))))   # one shape, held or vacant
        self.assertFalse(j['is_me'])
        self.assertEqual(self.holder('Engin').strip(), 'Engin: vacant in the proj roster (lanes: Data)')

    def test_flags_that_mean_nothing_are_refused(self):
        self.claimed('UI', 'sid-u', 'ui')
        for args in (['--holder'], ['--holder', ''], ['--holder', ' '], ['--holder', '--json'], ['--json'], ['UI', '--json'],
                     ['--holder', 'UI', 'Data'], ['--holder', 'UI', '--history'],
                     ['--holder', 'UI', '--release', 'UI'], ['--holder', 'UI', '--force']):
            r = run(CLAIM, self.e.env('sid-u'), *args)
            self.assertEqual(r.returncode, 1, (args, r.stdout))
            self.assertTrue(r.stderr.startswith('claude-lane: '), (args, r.stderr))
            self.assertEqual(r.stdout, '', args)
        self.assertEqual(self.e.roster()['lanes']['UI']['session_id'], 'sid-u')   # nothing was changed


if __name__ == '__main__':
    print('python %s' % sys.version.split()[0])
    unittest.main(verbosity=2)
