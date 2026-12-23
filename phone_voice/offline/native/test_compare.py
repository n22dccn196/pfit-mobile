import struct
import tempfile
import unittest
from pathlib import Path

from compare import compare, input_token_ids


class CompareTest(unittest.TestCase):
    def test_same_label_different_target(self):
        a = {
            "action": "click",
            "probability": 0.9,
            "element": {"id": 12, "label": "Toggle", "probability": 0.8},
            "json_action": {"x": 4, "y": 5},
        }
        b = {
            "result": {
                **a,
                "element": {"id": 13, "label": "Toggle", "probability": 0.6},
            }
        }
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "test.input"
            path.write_bytes(struct.pack("<7i", 3, 1, 2, 2, 11, 12, 13))
            result = compare(a, b, [[11, 12, 13]], input_token_ids(path))
        self.assertEqual(
            result["correct"], {"target": False, "action": True, "geometry": True}
        )
        self.assertEqual(result["probability"]["target"], (0.8, 0.6))
        self.assertTrue(result["input_tokens"]["match"])

    def test_missing(self):
        r = compare({"json_action": None}, {}, [[1, 2]], [1, 3])
        self.assertFalse(any(r["correct"].values()))
        self.assertFalse(r["input_tokens"]["match"])
