"""Convert paired local Android Home captures for an isolated DMA decision."""
import json, re
from pathlib import Path
from xml.etree import ElementTree
from PIL import Image

base = Path("out/live")
image = Image.open(base / "home.png").convert("RGB")
tree = ElementTree.fromstring((base / "home.xml").read_text().split("</hierarchy>")[0] + "</hierarchy>")
elements = []
for node in tree.iter("node"):
    a = node.attrib
    if a["package"] != "com.sonymobile.launcher":
        continue
    box = list(map(int, re.findall(r"-?\d+", a["bounds"])))
    assert len(box) == 4
    flags = {("is_" + key.replace("-", "_")): a.get(key) == "true" for key in
             ("clickable", "scrollable", "checkable", "checked", "selected", "focused", "long-clickable", "enabled")}
    elements.append(dict(text=a["text"] or None, content_description=a["content-desc"] or None,
                         hint_text=None, class_name=a["class"], package_name=a["package"],
                         resource_name=a["resource-id"], is_editable=False, is_visible=True,
                         bbox_pixels=dict(zip(("x_min", "y_min", "x_max", "y_max"), box)), **flags))
assert elements and any(el["text"] == "Chrome" for el in elements)
image.save(base / "home.jpg", quality=95)
case = dict(goal="Open Chrome", instruction="Tap the Chrome icon on the home screen.",
            elements=elements, width=image.width, height=image.height, history=[],
            apps=sorted({e["text"] for e in elements if e["text"]}))
(base / "home.json").write_text(json.dumps(case))
print("Launcher nodes",len(elements))
