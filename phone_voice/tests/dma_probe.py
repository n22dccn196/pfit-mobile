import base64
import io
import os

from PIL import Image, ImageDraw

from dma_phone import Device, make_agent


def event(row):
    print(
        row["type"],
        row.get("next", ""),
        row.get("complete", ""),
        row.get("error", "").split(":")[0],
        flush=True,
    )


class Screen(Device):
    def act(self, kind, **args):
        print("act", kind, self.command(kind, **args), flush=True)
        raise SystemExit


buf = io.BytesIO()
img = Image.new("RGB", (800, 480), "white")
ImageDraw.Draw(img).text(
    (400, 240), "Increment", fill="black", anchor="mm", font_size=26
)
img.save(buf, "PNG")
screen = {
    "image": base64.b64encode(buf.getvalue()).decode(),
    "width": 800,
    "height": 480,
    "package": "local.pfit.counter",
    "tree": [
        {
            "id": 0,
            "role": "Button",
            "text": "Increment",
            "bounds": "150 150 650 330",
            "click": True,
        }
    ],
}
d = Screen(None, screen)
a = make_agent(d)
a.on_event = event
if os.environ.get("DMA_DECIDE_TEST"):
    dec = a.executor.decide(
        "Tap Increment once", "Tap Increment", [], d.screenshot(), d.elements()
    )
    print("executor", dec["action"], a.executor.ms, flush=True)
if os.environ.get("DMA_COMPARE"):
    import statistics
    from concurrent.futures import ThreadPoolExecutor

    with ThreadPoolExecutor(2) as pool:
        for i in range(10):
            future = pool.submit(
                a.executor.decide,
                "Tap Increment once",
                "Tap Increment",
                [],
                d.screenshot(),
                d.elements(),
            )
            plan = a.planner.plan("Tap Increment once", [], d.elements())
            print(
                i,
                plan["next"],
                future.result()["action"],
                a.planner.ms[-1],
                a.executor.ms[-1],
                flush=True,
            )
    print("median", statistics.median(a.planner.ms), statistics.median(a.executor.ms))
    raise SystemExit
a.reset("Tap Increment once")
a.step()
