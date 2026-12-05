"""Tests for compact-reorient (Stocker TASK-885 Part 1; ported by NIS-1 without the holds tests). Hermetic: a temporary git repo with its own board,
temporary data and status directories. Never reads the real ~/.claude or ~/.claude-data.

    python3 tools/lanes/test_compact_reorient.py
"""
import json
import os
import subprocess
import tempfile
import unittest

HERE = os.path.dirname(os.path.realpath(__file__))
SCRIPT = os.path.join(HERE, 'compact-reorient')
ME = 'sess-me'


def card(cid, status, assignee, title='A card'):
    return ('---\nid: %s\ntitle: >-\n  %s\n  continued\nstatus: %s\nassignee:\n  - %s\npriority: low\n---\n\nbody\n'
            % (cid, title, status, assignee))


class Env:
    def __init__(self):
        self.tmp = tempfile.TemporaryDirectory()
        t = self.tmp.name
        self.repo = os.path.join(t, 'repo')
        self.data = os.path.join(t, 'data')
        self.status = os.path.join(t, 'status')
        os.makedirs(os.path.join(self.repo, 'backlog', 'tasks'))
        os.makedirs(os.path.join(self.repo, 'web', 'app'))
        os.makedirs(os.path.join(self.data, 'proj'))
        os.makedirs(self.status)
        subprocess.run(['git', 'init', '-q', self.repo], check=True)

    def roster(self, lanes):
        with open(os.path.join(self.data, 'proj', 'lanes.json'), 'w') as f:
            json.dump({'v': 1, 'project': 'proj', 'lanes': lanes}, f)

    def card(self, name, text):
        with open(os.path.join(self.repo, 'backlog', 'tasks', name), 'w') as f:
            f.write(text)

    def run(self, stdin=None, sid=ME, env_sid=None, project='proj', project_dir=None):
        e = dict(os.environ, CLAUDE_DATA_DIR=self.data, CLAUDE_STATUS_DIR=self.status)
        e.pop('CLAUDE_CODE_SESSION_ID', None)
        e.pop('CLAUDE_LANES_PROJECT', None)
        if project:
            e['CLAUDE_LANES_PROJECT'] = project
        e.pop('CLAUDE_PROJECT_DIR', None)
        if project_dir:
            e['CLAUDE_PROJECT_DIR'] = project_dir
        if env_sid:
            e['CLAUDE_CODE_SESSION_ID'] = env_sid
        if stdin is None:
            stdin = json.dumps({'session_id': sid, 'cwd': os.path.join(self.repo, 'web', 'app'),
                                'source': 'compact', 'hook_event_name': 'SessionStart'})
        p = subprocess.run([SCRIPT], input=stdin, capture_output=True, text=True, env=e, timeout=10)
        return p.returncode, p.stdout, p.stderr


class CompactReorient(unittest.TestCase):
    def setUp(self):
        self.e = Env()
        self.e.roster({'Platform': {'session_id': ME, 'name': 'me'},
                       'Engine': {'session_id': 'sess-other', 'name': 'other'}})
        self.e.card('task-1 - a.md', card('TASK-1', 'In Progress', 'platform', 'Mine in progress'))
        self.e.card('task-2 - b.md', card('TASK-2', 'Platform', 'platform', 'Mine queued'))
        self.e.card('task-3 - c.md', card('TASK-3', 'In Progress', 'engine', 'Theirs in progress'))

    def tearDown(self):
        self.e.tmp.cleanup()

    def test_holder_gets_lane_cards_and_the_instruction(self):
        with open(os.path.join(self.e.status, ME), 'w') as f:
            f.write('TASK-1\n')
        rc, out, err = self.e.run()
        self.assertEqual(rc, 0, err)
        self.assertIn('You were just compacted', out)
        self.assertIn('holds: Platform.', out)
        self.assertIn('TASK-1 Mine in progress continued', out)      # a folded title is joined
        self.assertIn('In Progress on main\'s board: TASK-1 Mine in progress continued\n', out)  # queued TASK-2 not here
        self.assertIn('queue top 3 (a parked card may carry live promises): TASK-2 Mine queued', out)
        self.assertNotIn('TASK-3', out)                              # another lane's card
        self.assertNotIn('holds declared', out)                      # Stocker's holds are not ported
        self.assertIn('Status-line badge: TASK-1', out)
        self.assertIn('the card wins, EXCEPT for anything in your summary newer than the card\'s last note', out)

    def test_no_lane_is_silent(self):
        rc, out, _ = self.e.run(sid='sess-nobody')
        self.assertEqual((rc, out), (0, ''))

    def test_session_id_from_env_when_stdin_lacks_it(self):
        rc, out, _ = self.e.run(stdin=json.dumps({'cwd': os.path.join(self.e.repo, 'web', 'app')}), env_sid=ME)
        self.assertEqual(rc, 0)
        self.assertIn('holds: Platform.', out)

    def test_failures_print_nothing_and_exit_0(self):
        with open(os.path.join(self.e.data, 'proj', 'lanes.json'), 'w') as f:
            f.write('{torn')
        self.assertEqual(self.e.run()[:2], (0, ''))                              # torn roster
        self.assertEqual(self.e.run(stdin='not json')[:2], (0, ''))              # garbage stdin, no env id
        self.assertEqual(self.e.run(stdin='{"session_id": "x", "cwd": "/nonexistent"}', project=None)[:2],
                         (0, ''))                                                # not in a repo

    def test_real_board_shapes(self):
        # Round 1: a folded title must stop at the next key; quoted titles, '@' assignees and a
        # frontmatter past 4096 bytes are all real board shapes.
        self.e.card('task-4 - d.md', '---\nid: TASK-4\ntitle: >-\n  Folded\nstatus: In Progress\nassignee:\n  - platform\n'
                    'references:\n  -\n    servers/trading/docs/adrs/ADR-LEAK.md\n---\n')
        self.e.card('task-5 - e.md', "---\nid: TASK-5\ntitle: 'It''s quoted'\nstatus: In Progress\nassignee:\n  - '@platform'\n---\n")
        self.e.card('task-6 - f.md', '---\nid: TASK-6\ntitle: Long one\nstatus: In Progress\nassignee:\n  - platform\n'
                    'labels:\n' + ''.join('  - label%d\n' % i for i in range(600)) + '---\n')
        rc, out, _ = self.e.run()
        self.assertIn('TASK-4 Folded;', out)
        self.assertNotIn('ADR-LEAK', out)
        self.assertIn("TASK-5 It's quoted", out)
        self.assertIn('TASK-6 Long one', out)

    def test_queue_top_is_in_ordinal_order_and_capped(self):
        # TASK-885 Part 2 restatements (coordinator, UI, Data): a parked card carries promises too.
        for n, o in ((7, 50), (8, 10), (9, 30), (10, 5)):
            self.e.card('task-%d - q.md' % n, card('TASK-%d' % n, 'Platform', 'platform', 'Q%d' % n)
                        .replace('priority: low\n', 'priority: low\nordinal: %d\n' % o))
        self.e.card('task-11 - o.md', card('TASK-11', 'Engine', 'engine', 'Other lane').replace(
            'priority: low\n', 'priority: low\nordinal: 1\n'))
        rc, out, _ = self.e.run()
        self.assertIn('queue top 3 (a parked card may carry live promises): TASK-10 Q10 continued; TASK-8 Q8 continued; TASK-9 Q9 continued\n', out)
        self.assertNotIn('TASK-11', out)

    def test_project_dir_wins_over_a_wandered_shell_cwd(self):
        other = tempfile.mkdtemp(dir=self.e.tmp.name)
        subprocess.run(['git', 'init', '-q', other], check=True)
        stdin = json.dumps({'session_id': ME, 'cwd': other})
        rc, out, _ = self.e.run(stdin=stdin, project_dir=os.path.join(self.e.repo, 'web', 'app'))
        self.assertIn('TASK-1 Mine in progress continued', out)


class DefaultProject(unittest.TestCase):
    # NIS-1 addition (a): with no CLAUDE_LANES_PROJECT the hook reads utility-portal-azure-demo's
    # roster, not one named after the checkout's folder.
    def test_default_roster_is_this_projects(self):
        e = Env()
        self.addCleanup(e.tmp.cleanup)
        os.makedirs(os.path.join(e.data, 'utility-portal-azure-demo'))
        with open(os.path.join(e.data, 'utility-portal-azure-demo', 'lanes.json'), 'w') as f:
            json.dump({'v': 1, 'project': 'utility-portal-azure-demo',
                       'lanes': {'Platform': {'session_id': ME, 'name': 'me'}}}, f)
        rc, out, err = e.run(project=None)
        self.assertEqual(rc, 0, err)
        self.assertIn('The roster (utility-portal-azure-demo) says this session holds: Platform.', out)


class RulesChanged(unittest.TestCase):
    # TASK-938: a rule file committed after the session's transcript was created is named.
    def setUp(self):
        self.e = Env()
        self.e.roster({'Platform': {'session_id': ME, 'name': 'me'}})
        r = self.e.repo
        git = lambda *a, **kw: subprocess.run(['git', '-C', r, *a], check=True, capture_output=True, env=dict(os.environ, **kw))
        git('checkout', '-q', '-b', 'main')
        os.makedirs(os.path.join(r, '.claude'))
        with open(os.path.join(r, '.claude', 'CLAUDE.md'), 'w') as f:
            f.write('rules v1\n')
        with open(os.path.join(r, 'README'), 'w') as f:
            f.write('x\n')
        git('add', '.')
        git('-c', 'user.email=t@t', '-c', 'user.name=t', 'commit', '-q', '-m', 'v1',
            GIT_AUTHOR_DATE='2026-10-01T00:00:00Z', GIT_COMMITTER_DATE='2026-10-01T00:00:00Z')
        self.git = git
        self.transcript = os.path.join(self.e.tmp.name, 't.jsonl')
        with open(self.transcript, 'w') as f:
            f.write('{}\n')

    def tearDown(self):
        self.e.tmp.cleanup()

    def run_hook(self):
        return self.e.run(stdin=json.dumps({'session_id': ME, 'cwd': os.path.join(self.e.repo, 'web', 'app'),
                                            'transcript_path': self.transcript}))[1]

    def test_unchanged_rules_say_nothing(self):
        self.assertNotIn('RULES CHANGED', self.run_hook())

    def test_a_rule_landed_after_the_session_started_is_named(self):
        with open(os.path.join(self.e.repo, '.claude', 'CLAUDE.md'), 'w') as f:
            f.write('rules v2\n')
        self.git('-c', 'user.email=t@t', '-c', 'user.name=t', 'commit', '-q', '-am', 'v2',
                 GIT_AUTHOR_DATE='2090-01-01T00:00:00Z', GIT_COMMITTER_DATE='2090-01-01T00:00:00Z')
        out = self.run_hook()
        self.assertIn('RULES CHANGED since this session started: .claude/CLAUDE.md.', out)

    def test_no_transcript_says_nothing(self):
        out = self.e.run()[1]
        self.assertNotIn('RULES CHANGED', out)


class RuleFilesFlag(unittest.TestCase):
    def test_prints_the_one_list_including_rules_dir(self):
        # CLAUDE.md and nis-pickup read the list from here, so .claude/rules must be in it.
        out = subprocess.run([SCRIPT, '--rule-files'], capture_output=True, text=True, check=True).stdout.split()
        for f in ['.claude/CLAUDE.md', '.claude/rules', '.claude/skills', '.claude/agents', '.claude/settings.json',
                  'docs/process', 'dev-practices.json']:
            self.assertIn(f, out)


if __name__ == '__main__':
    unittest.main()
