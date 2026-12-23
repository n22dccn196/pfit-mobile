import unittest
from bench import summarize

class ReportTest(unittest.TestCase):
    def test_done_is_not_evidence(self):
        events = [(1, 'auto=true'), (2, 'decision=tap'), (3, 'approval_requested'),
                  (4, 'executed=tap accepted=false'), (6, 'end reason=done')]
        row = summarize(events)
        self.assertEqual((row['seconds'], row['steps'], row['approvals'], row['failed']), (5,1,1,1))
        self.assertEqual(row['status'], 'REVIEW')

    def test_filtered_trace(self):
        from bench import trace
        lines = ["10.2  21 21 I E07Flow : session=1 step=0 auto=true",
                 "10.3  22 22 I E07Flow : session=1 step=0 auto=true",
                 "10.4  21 21 I E07Flow : session=1 step=1 decision=open",
                 "11.5  21 21 I E07Flow : session=3 step=0 auto=true"]
        self.assertEqual(trace(lines, '21'), [(10.2,'auto=true'), (10.4,'decision=open')])

    def test_comparison(self):
        from report import render
        base = dict(version='v1', apk='a', rows=[dict(task=1, input='text', status='PASS',
                    approvals=0, steps=2, failed=0, stale=0, seconds=4)])
        new = dict(version='v2', apk='b', rows=[dict(base['rows'][0],seconds=6)])
        output = render(new, base)
        self.assertIn('+2.00', output)
        self.assertIn('NOT_RUN', output)
        self.assertIn('1/10', output)

    def test_missing_or_interrupted_sessions(self):
        self.assertEqual(summarize([])['status'], 'INCOMPLETE')
        self.assertEqual(summarize([(1,'auto=true'),(4,'approval_requested')])['status'], 'APPROVAL')
        self.assertEqual(summarize([(1,'auto=true'),(2,'pause_for_system_permission')])['status'], 'PERMISSION')

    def test_approval_with_detail(self):
        row = summarize([(1, 'auto=true'), (2, 'approval_requested op=tap')])
        self.assertEqual((row['approvals'], row['status']), (1, 'APPROVAL'))

    def test_grade_separates_screen_from_autonomy(self):
        from report import grade
        row = dict(reason='', approvals=1, status='APPROVAL')
        grade(row, 'PASS')
        self.assertEqual((row['screen_result'],row['status']), ('PASS','APPROVAL'))

    def test_foreground_evidence(self):
        from report import observe
        row = dict(task=1, reason='', approvals=1, status='APPROVAL')
        observe(row, 'com.google.android.youtube')
        self.assertEqual((row['status'],row['screen_result']), ('APPROVAL','PASS'))
        row = dict(task=2, reason='done', approvals=0, status='REVIEW')
        observe(row, 'com.google.android.youtube')
        self.assertEqual(row['status'], 'REVIEW')

class MarkerTest(unittest.TestCase):
    def test_only_tap_idle_marker_with_known_geometry(self):
        from bench import marker_position
        title = "Window #0 Window{abc u0 PFITIdle}:\n"
        left = " mAttrs={(0,160)(43x122) gr=TOP LEFT CENTER ty=ACCESSIBILITY_OVERLAY"
        self.assertEqual(marker_position(title + left), (21, 221))
        self.assertEqual(marker_position(title + left.replace('160','305')), (21,366))
        self.assertIsNone(marker_position(title + left.replace('160','900')))
        self.assertIsNone(marker_position(title.replace('Idle','Running') + left))
        self.assertIsNone(marker_position(title + "Window #1 Window{c u0 Other}:\n" + left))

class OutcomeTest(unittest.TestCase):
    def test_separate_unknown_stops_and_intervention(self):
        from report import outcomes
        rows = [dict(status="PASS",reason="done"),dict(status="FAIL",reason="done"),
                dict(status="BLOCKED",reason="reset"),dict(status="BLOCKED",reason="stopped"),
                dict(status="APPROVAL",reason=""),dict(status="REVIEW",reason="done"),
                dict(status="INCOMPLETE",reason="")]
        self.assertEqual(outcomes(rows), dict(passed=1,failed=1,reset=1,blocked=1,
                                             intervention=1,unverified=2))

    def test_approval_before_done_remains_visible(self):
        from report import outcomes
        row = summarize([(1, "approval_requested"), (2, "approved"), (3, "end reason=done")])
        self.assertEqual(outcomes([row])["intervention"], 1)
        self.assertEqual(outcomes([row])["unverified"], 1)
