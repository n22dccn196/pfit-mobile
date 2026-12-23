from pro_phone import step

if __name__ == "__main__":
    import base64
    import io

    from PIL import Image, ImageDraw

    data = {
        "mode": "pro",
        "task": "a",
        "goal": "Tap the Increment button once.",
        "width": 800,
        "height": 1340,
        "tree": [{"id": 0, "bounds": "100 200 700 400", "click": True}],
        "history": [],
    }
    for turn in range(10):
        img = Image.new("RGB", (800, 1340), "white")
        draw = ImageDraw.Draw(img)
        draw.rectangle((100, 200, 700, 400), fill="blue")
        draw.text((400, 300), "Increment", fill="white", anchor="mm", font_size=42)
        draw.text(
            (400, 500),
            "Count: " + str(len(data["history"])),
            fill="black",
            anchor="mm",
            font_size=42,
        )
        buf = io.BytesIO()
        img.save(buf, "PNG")
        data.update(turn=turn, image=base64.b64encode(buf.getvalue()).decode())
        cmd = step(data)
        print(turn, cmd["op"], cmd.get("text"), flush=True)
        if cmd["op"] == "observe":
            continue
        if cmd["op"] != "tap" or data["history"]:
            break
        data["history"].append(dict(cmd, result="accepted"))
    if (
        cmd["op"] != "done"
        or len(data["history"]) != 1
        or data["history"][0]["target"] != 0
    ):
        raise SystemExit("Expected one verified tap and Pro completion")
