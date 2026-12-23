"""Exercise TLS -> Flash -> GPU with synthetic screenshots, no device controls."""
import base64
import io
import json
import ssl
import urllib.request
from pathlib import Path
from PIL import Image, ImageDraw
from endpoint import URL

context = ssl.create_default_context(cafile="private/res/raw/demo.pem")
token = Path("private/token").read_text().strip()
youtube = "com.google.android.youtube"
data = dict(goal="Mở YouTube và tìm nhạc Sơn Tùng", apps=[youtube+" = YouTube"],
            package="vn.e07.voice", history=[])


def request():
    buf = io.BytesIO()
    frame = Image.new("RGB", (480, 720), "white")
    draw = ImageDraw.Draw(frame)
    for i, item in enumerate(data["tree"]):
        draw.text((10, 50*i+20), item["text"], fill="black")
    frame.save(buf, "JPEG")
    data["image"] = base64.b64encode(buf.getvalue()).decode()
    req = urllib.request.Request(URL.replace("/voice", "/step"), json.dumps(data).encode(),
                                 {"Authorization": "Bearer " + token})
    with urllib.request.urlopen(req, context=context, timeout=40) as response:
        action = json.load(response)
    print(action)
    return action


if __name__ == "__main__":
    data["tree"] = [{"id":0, "text":"E07 Voice"}]
    first = request()
    assert first["op"] == "open" and first["text"] == youtube
    data["history"].append(dict(first, result="accepted"))
    data["package"] = youtube
    data["tree"] = [{"id":0,"text":"YouTube"}, {"id":1,"click":True,"text":"Search"}]
    second = request()
    assert second["op"] == "tap" and second["target"] == 1

    # Exercise the real visual judge on a foreground app, input alone and results.
    def screen(labels):
        data["tree"] = [dict(id=i, text=t, role="TextView") for i,t in enumerate(labels)]

    data["goal"] = "Open YouTube"
    screen(["YouTube", "Home", "Shorts", "Subscriptions"])
    assert request()["op"] == "done", "visible launch should finish"
    data["goal"] = "Open YouTube and search for lofi music without playing a video"
    data["history"].append(dict(op="type", text="lofi music", result="accepted"))
    screen(["YouTube", "lofi music", "Search"])
    data["tree"][1].update(role="EditText", edit=True)
    assert request()["op"] != "done", "input alone is not a result"
    data["history"].append(dict(op="enter", result="accepted"))
    screen(["YouTube", "lofi music", "Filters", "All", "Lofi music mix - 1M views",
            "Calm lofi music - 300K views"])
    assert request()["op"] == "done", "visible search results should finish"
