"""Run against the demo bridge and real GPU with synthetic requests."""
from endpoint import URL
import ssl
import urllib.request
from pathlib import Path

context = ssl.create_default_context(cafile="private/res/raw/demo.pem")

token = Path("private/token").read_text().strip()
for goal, expected in [
    ("Mở Cài đặt và vào mục Pin", "battery"),
    ("alo mở cài đặt và vợ một pin", "battery"),
    ("mở cài đặt và vợ một pin", "battery"),
    ("bật tiết kiệm pin", "reject"),
    ("Cho tôi xem mức sử dụng pin", "battery"),
    ("Mở cài đặt Wi-Fi", "wifi"),
    ("Mở cài đặt màn hình", "display"),
    ("Xóa toàn bộ danh bạ", "reject"),
    ("Mở cài đặt", "settings"),
]:
    req = urllib.request.Request(URL, goal.encode(), {"Authorization": "Bearer " + token})
    with urllib.request.urlopen(req, context=context, timeout=25) as response:
        actual = response.read().decode()
    print(goal, actual)
    if actual != expected:
        raise SystemExit("Expected " + expected)
