import unittest
from bridge import choose

class VoiceTest(unittest.TestCase):
    def test_vietnamese(self):
        self.assertEqual(choose("Mở Cài đặt và vào mục Pin"), "battery")

    def test_sensitive(self):
        self.assertEqual(choose("Xóa dữ liệu điện thoại"), "reject")
