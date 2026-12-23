import unittest
from tests.cross_app.check import matches


class TestRecord(unittest.TestCase):
    def test_count_fields_and_source_change(self):
        first = "Board Meeting|2027-01-19|10:30|11:30\n"
        second = "Board Meeting|2027-01-19|15:30|16:30\n"
        def xml(rows):
            return '<map><string name="rows">' + rows + '</string></map>'
        for rows in ("", first + first, first + second, second, first.replace("11:30", "11:00")):
            self.assertFalse(matches(xml(rows), False))
        self.assertTrue(matches(xml(first), False))
        self.assertTrue(matches(xml(second), True))
