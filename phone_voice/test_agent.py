import unittest
from agent import validate, checked_action


class AgentTest(unittest.TestCase):
    def test_requires_both(self):
        base = dict(goal="Mở máy tính", package="vn.e07.voice", apps=[], history=[])
        for data in [{"tree": [{}]}, {"image": "/9j/2Q=="}, {"image": "/9j/2Q==", "tree": []},
                     {"image": "AAAA", "tree": [{}]}]:
            with self.assertRaises(ValueError):
                validate(dict(base, **data))

    def test_restrict_actions(self):
        for act in [dict(op="shell"), dict(op="tap", target=3),
                    dict(op="type", target=0, text=""), dict(op="tap", target=-1)]:
            with self.assertRaises(ValueError):
                checked_action(act, 2)
        self.assertEqual(checked_action(dict(op="tap", target=1), 2)["target"], 1)
