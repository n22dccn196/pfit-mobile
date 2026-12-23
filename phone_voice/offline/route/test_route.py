import unittest

from evaluate import route


class RouteTest(unittest.TestCase):
    def test_app_noun(self):
        self.assertEqual(route("Cho mình vào ứng dụng xem giờ", "A"), "A")
        self.assertEqual(route("bat ung dung dong ho", "A"), "A")

    def test_negative(self):
        self.assertEqual(route("Đừng mở ứng dụng đồng hồ", "A"), "D")
        self.assertEqual(route("Dung mo dong ho", "A"), "D")

    def test_compound_and_wrong_operator(self):
        self.assertEqual(route("Mở đồng hồ rồi xóa báo thức", "A"), "D")
        self.assertEqual(route("Tính 12 cộng 3", "C"), "D")
