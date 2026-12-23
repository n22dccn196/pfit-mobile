import unittest

from compact import shortlist


class CompactTest(unittest.TestCase):
    def test_order_and_cap(self):
        apps = ["Mail", "Cx File Explorer", "Maps", "File Manager"]
        self.assertEqual(shortlist(apps, "open cx file explorer", 2), apps[1::2])
        self.assertEqual(shortlist(apps, "unrelated", 2), apps[:2])
        self.assertEqual(apps[0], "Mail")
