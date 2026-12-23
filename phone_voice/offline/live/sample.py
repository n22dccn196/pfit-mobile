"""Synthetic 320x736 launcher for the 46x20 JNI fixture. No device input."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

def generate(base):
    base.mkdir(parents=True, exist_ok=True)
    names = ["Calendar", "Chrome", "Settings", "Camera"]
    image = Image.new("RGB", (320, 736), "#203044")
    draw = ImageDraw.Draw(image)
    elements = []
    for i, name in enumerate(names):
        x, y = 16 + (i % 2) * 152, 64 + (i // 2) * 144
        draw.rectangle((x, y, x+136, y+96), fill="#416080")
        draw.text((x+10, y+40), name, fill="white")
        elements.append(dict(text=name, class_name="android.widget.TextView",
            package_name="local.pfit.launcher", is_visible=True, is_enabled=True,
            is_clickable=True, bbox_pixels=dict(x_min=x, y_min=y, x_max=x+136, y_max=y+96)))
    case = dict(goal="Open Chrome", instruction="Tap the Chrome icon on the home screen.",
                elements=elements, width=320, height=736, apps=names, history=[])
    image.save(base / "home.jpg", quality=95)
    (base / "home.json").write_text(json.dumps(case), encoding="utf-8")

if __name__ == "__main__":
    generate(Path("out/sample"))
