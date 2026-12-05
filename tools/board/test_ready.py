"""Tests for tools/board/ready.sh (NIS-1). Hermetic: a temporary board directory (READY_BOARD_DIR).

    python3 tools/board/test_ready.py
"""
import os
import subprocess
import tempfile
import unittest

HERE = os.path.dirname(os.path.realpath(__file__))
READY = os.path.join(HERE, 'ready.sh')


def card(cid, status, deps=None, ordinal=None, title='A card', inline=False):
    fm = ['id: %s' % cid, 'title: >-', '  %s' % title, '  continued', 'status: %s' % status,
          'assignee:', '  - %s' % status.lower()]
    if deps is None or deps == []:
        fm.append('dependencies: []')
    elif inline:
        fm.append('dependencies: [%s]' % ', '.join(deps))
    else:
        fm += ['dependencies:'] + ['  - %s' % d for d in deps]
    if ordinal is not None:
        fm.append('ordinal: %s' % ordinal)
    return '---\n%s\n---\n\nbody\n' % '\n'.join(fm)


class Ready(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.board = self.tmp.name

    def tearDown(self):
        self.tmp.cleanup()

    def put(self, cid, *a, **kw):
        with open(os.path.join(self.board, '%s - x.md' % cid.lower()), 'w') as f:
            f.write(card(cid, *a, **kw))

    def ready(self, lane, *extra):
        p = subprocess.run([READY, lane, *extra], capture_output=True, text=True,
                           env=dict(os.environ, READY_BOARD_DIR=self.board))
        self.assertEqual(p.returncode, 0, p.stderr)
        return [l.split()[0] for l in p.stdout.splitlines()], p.stderr

    def test_only_cards_whose_dependencies_are_all_done(self):
        self.put('NIS-1', 'Done')
        self.put('NIS-2', 'In Progress')
        self.put('NIS-3', 'Platform', ['NIS-1'], ordinal=2000)            # ready
        self.put('NIS-4', 'Platform', ['NIS-1', 'NIS-2'], ordinal=1000)   # NIS-2 not Done
        self.put('NIS-5', 'Platform', [], ordinal=3000)                   # no dependencies: ready
        self.assertEqual(self.ready('Platform')[0], ['NIS-3', 'NIS-5'])

    def test_queue_order_is_ordinal_then_id_with_no_ordinal_last(self):
        self.put('NIS-10', 'Data', ordinal=500)
        self.put('NIS-9', 'Data')
        self.put('NIS-2', 'Data', ordinal=500)
        self.put('NIS-11', 'Data', ordinal=100)
        self.assertEqual(self.ready('Data')[0], ['NIS-11', 'NIS-2', 'NIS-10', 'NIS-9'])

    def test_other_lanes_and_columns_are_left_out(self):
        self.put('NIS-1', 'UI')
        self.put('NIS-2', 'Done')
        self.put('NIS-3', 'In Progress')
        self.put('NIS-4', 'Later')
        self.assertEqual(self.ready('Services')[0], [])
        self.assertEqual(self.ready('ui')[0], ['NIS-1'])                  # lane name is case-insensitive

    def test_a_missing_dependency_holds_the_card_and_is_named(self):
        self.put('NIS-1', 'Services', ['NIS-99'])
        ids, err = self.ready('Services')
        self.assertEqual(ids, [])
        self.assertIn('NIS-1 depends on NIS-99, which has no card', err)

    def test_inline_and_lower_case_dependencies_read(self):
        self.put('NIS-1', 'Done')
        self.put('NIS-2', 'Done')
        self.put('NIS-3', 'UI', ['nis-1', 'NIS-2'], inline=True)
        self.assertEqual(self.ready('UI')[0], ['NIS-3'])

    def test_limit(self):
        for n in range(1, 5):
            self.put('NIS-%d' % n, 'Platform', ordinal=n)
        self.assertEqual(self.ready('Platform', '2')[0], ['NIS-1', 'NIS-2'])


if __name__ == '__main__':
    unittest.main()
