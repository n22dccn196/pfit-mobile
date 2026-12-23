"""Android transport for the reference DMAgent. No ADB execution."""

import asyncio
import base64
import io
import os
import re
import unicodedata
import uuid

from pro_phone import Phone, translate


def resolve_launcher(entries, name):
    """Resolve only a unique installed package, preferring exact labels over folded ones."""
    def normalized(value):
        return " ".join(unicodedata.normalize("NFC", value).casefold().split())

    def folded(value):
        return "".join(c for c in unicodedata.normalize("NFD", value.replace("đ", "d"))
                       if not unicodedata.combining(c))

    wanted = normalized(name or "")
    if not wanted:
        return None
    exact, fallback = set(), set()
    key = folded(wanted)
    for entry in entries:
        package, sep, label = entry.partition(" = ")
        if not sep or not package:
            continue
        if package == name.strip():
            return package
        label = normalized(label)
        if label == wanted:
            exact.add(package)
        elif folded(label) == key:
            fallback.add(package)
    matches = exact or fallback
    return next(iter(matches)) if len(matches) == 1 else None


class NeedsHuman(BaseException):
    """Exit the agent retry loop without treating a refusal as an inference error."""


class CalendarCreated(BaseException):
    """A title-only calendar request was verified by the Android provider."""


def calendar_complete(goal, title):
    if not title:
        return False
    return goal.strip() in (f'Tạo lịch “{title}”', f'Tạo lịch "{title}"')


def same_field(before, after, target):
    def field(screen):
        return next((row for row in screen["tree"] if row["id"] == target), None)

    old, new = field(before), field(after)
    return (old and new and old.get("focused") and old.get("edit")
            and all(old.get(k) == new.get(k) for k in ("role", "text", "label", "parent")))


class Device(Phone):
    @property
    def env(self):
        return self

    def execute_action(self, action):
        if action.name != "answer":
            raise asyncio.CancelledError

    def current_package(self):
        return self.screen["package"]

    def ocr_labels(self, image, elements):
        return 0

    def screenshot(self):
        from PIL import Image

        image = Image.open(io.BytesIO(base64.b64decode(self.screen["image"])))
        return image.convert("RGB").resize(
            (self.screen["width"], self.screen["height"])
        )

    def viewport(self):
        # Window captures of floating dialogs include symmetric shadow insets.
        # Accessibility bounds are absolute display coordinates.
        rows = self.screen["tree"]
        if not rows or rows[0].get("parent") != -1 or rows[0].get("pane"):
            return self.screen
        l, t, r, b = map(int, rows[0]["bounds"].split())
        w, h = self.screen["width"], self.screen["height"]
        if (r <= w and b <= h) or r - l > w or b - t > h:
            return self.screen
        dx, dy = l - (w - (r - l)) // 2, t - (h - (b - t)) // 2
        def local(row):
            x, y, right, bottom = map(int, row["bounds"].split())
            return dict(row, bounds=f"{x-dx} {y-dy} {right-dx} {bottom-dy}")
        return dict(self.screen, tree=[local(row) for row in rows])

    def elements(self):
        result = []
        for row in self.viewport()["tree"]:
            box = dict(
                zip(
                    ("x_min", "y_min", "x_max", "y_max"),
                    map(int, row["bounds"].split()),
                    strict=True,
                )
            )
            result.append(
                {
                    "bbox_pixels": box,
                    "text": row.get("text"),
                    "content_description": row.get("label"),
                    "class_name": row.get("role", ""),
                    "package_name": self.current_package(),
                    "is_clickable": bool(row.get("click")),
                    "is_editable": bool(row.get("edit")),
                    "is_scrollable": bool(row.get("scroll")),
                    "is_visible": True,
                    "is_enabled": row.get("enabled", True),
                    "is_checked": row.get("checked", False),
                    "is_checkable": row.get("checkable", False),
                    "is_focused": row.get("focused", False),
                    "is_selected": row.get("selected", False),
                }
            )
        return result

    def command(self, kind, **args):
        if kind == "type" and "x" not in args and "y" not in args:
            fields = [r for r in self.screen["tree"] if r.get("focused")
                      and r.get("edit") and r.get("enabled", True)]
            if len(fields) == 1 and args.get("text"):
                return {"op": "type", "target": fields[0]["id"], "text": args["text"]}
            return None
        if kind in ("click", "type") and "x" in args and "y" in args:
            point = [
                args["x"] * 1000 / self.screen["width"],
                args["y"] * 1000 / self.screen["height"],
            ]
            if kind == "click":
                return translate(self.viewport(), "click", {"target": point})
            return translate(
                self.viewport(),
                "input_text",
                {"target": point, "text": args["text"], "clear_exist": True},
            )
        if kind == "open_app":
            package = resolve_launcher(self.screen["apps"], args.get("app"))
            return {"op": "open", "text": package} if package else None
        if kind == "back":
            return {"op": "back"}
        if kind == "scroll" and args["direction"] in ("up", "down"):
            return {"op": "scroll_" + args["direction"]}
        return None

    def act(self, kind, **args):
        if kind == "wait":
            import time

            time.sleep(min(5, args.get("seconds", 1)))
            self.refresh({"op": "observe"})
            return
        cmd = self.command(kind, **args)
        if not cmd:
            # No command was sent. Give the planner one fresh observation before
            # abandoning a target, but never replay an uncertain write.
            if (self.screen.get("continuous") is True and not self.screen.get("pending")
                    and not getattr(self, "retried_target", False)):
                self.retried_target = True
                self.refresh({"op": "observe"})
                raise RuntimeError("unsupported target, replan using fresh observation")
            raise NeedsHuman("unsupported_target")
        before = self.screen
        cmd["receipt"] = uuid.uuid4().hex
        self.refresh(cmd)
        last = (self.screen["history"] or [{}])[-1]
        if (kind == "type" and last.get("receipt") == cmd["receipt"]
                and last.get("result") == "not executed: target_changed"
                and before.get("package") == self.screen.get("package")
                and before.get("continuous") is True and not self.screen.get("pending")):
            # Keyboard layout changed before dispatch. Retry once for the same field.
            fresh = self.command("type", text=args["text"])
            if fresh and fresh["target"] == cmd["target"] and same_field(before, self.screen, cmd["target"]):
                cmd = dict(fresh, receipt=uuid.uuid4().hex)
                self.refresh(cmd)
                last = (self.screen["history"] or [{}])[-1]
        if (
            last.get("receipt") != cmd["receipt"]
            or last.get("result") != "accepted"
            or self.screen.get("pending")
        ):
            raise NeedsHuman("unverified_action")
        title = last.get("insertedTitle")
        if (title and kind == "click" and self.current_package() == "com.samsung.android.calendar"
                and calendar_complete(self.screen.get("goal", ""), title)):
            raise CalendarCreated(title)


class TakeOver:
    def __init__(self, device):
        self.device = device

    def ask(self, request):
        kind = request["kind"]
        if kind not in ("low_confidence", "sensitive"):
            raise NeedsHuman(kind)
        before = self.device.screen
        receipt = uuid.uuid4().hex
        self.device.refresh(
            {
                "op": "approve",
                "reason": kind,
                "receipt": receipt,
                "text": request["action"],
            }
        )
        after = self.device.screen
        last = (after.get("history") or [{}])[-1]
        if (
            last.get("receipt") != receipt
            or last.get("result") != "approved"
            or any(
                before.get(k) != after.get(k)
                for k in ("package", "tree", "width", "height")
            )
        ):
            raise NeedsHuman("unverified_action")
        return {"approved": True, "by": "android"}


def planner_request(body):
    """Constrain decoding to the existing planner and reflection wire formats."""
    import requests

    string = {"type": "string"}
    if body["messages"][0]["role"] == "system":
        fields = {
            "thought": string,
            "next": {
                "enum": [
                    "local_goal",
                    "answer",
                    "scroll",
                    "back",
                    "home",
                    "ask_user",
                    "finish",
                ]
            },
            "instruction": string,
            "text": string,
            "direction": {"enum": ["up", "down", "left", "right"]},
            "question": string,
        }
        required = ["thought", "next"]
    else:
        fields = {"complete": {"type": "boolean"}, "thought": string, "missing": string}
        required = ["complete"]
    schema = {
        "type": "object",
        "properties": fields,
        "required": required,
        "additionalProperties": False,
    }
    response = requests.post(
        "http://127.0.0.1:18192/v1/chat/completions",
        json={
            **body,
            "response_format": {
                "type": "json_schema",
                "json_schema": {"name": "plan", "schema": schema},
            },
        },
        timeout=45,
    )
    response.raise_for_status()
    return response.json()["choices"][0]["message"]["content"]


def phone_policy(screen):
    from mobile_use.agents.dma.safety import Policy

    if screen.get("continuous") is not True:
        return Policy()

    class ContinuousPolicy(Policy):
        def over_budget(self, steps):
            return "stopped by the operator" if self.stop.is_set() else None

    return ContinuousPolicy(approve_sensitive=False, ask_when_unsure=False)


def make_agent(device):
    from mobile_use.agents.dma.planner import Planner
    from mobile_use.agents.dma_agent import DMAgent

    model = os.environ["DMA_PLANNER"]
    planner = Planner(
        "http://127.0.0.1:18192/v1/chat/completions",
        "local",
        model,
        post=planner_request,
    )
    return DMAgent(
        device=device,
        approver=TakeOver(device),
        policy=phone_policy(device.screen),
        planner=planner,
        dma_url="http://127.0.0.1:18701",
        llm_url=planner.url,
        llm_key="local",
        llm_model=model,
    )


def route_slots(goal):
    """Ask for literal place spans only. The phone validates and selects the mode."""
    import json
    import requests

    fields = {"origin": {"type": "string"}, "destination": {"type": "string"}}
    body = {
        "model": os.environ["DMA_PLANNER"], "temperature": 0, "max_tokens": 96,
        "messages": [
            {"role": "system", "content": "Extract origin and destination verbatim from Vietnamese directions. "
             "Exclude transport mode, punctuation and filler words. Return empty strings if ambiguous."},
            {"role": "user", "content": goal}],
        "response_format": {"type": "json_schema", "json_schema": {"name": "route",
            "schema": {"type": "object", "properties": fields, "required": list(fields),
                       "additionalProperties": False}}}
    }
    try:
        response = requests.post("http://127.0.0.1:18192/v1/chat/completions", json=body, timeout=12)
        response.raise_for_status()
        slots = json.loads(response.json()["choices"][0]["message"]["content"])
        if all(isinstance(slots[k], str) and slots[k] and slots[k] in goal for k in fields):
            return {"op": "route", "origin": slots["origin"], "destination": slots["destination"]}
    except (requests.RequestException, ValueError, KeyError, TypeError, IndexError):
        pass
    return None


def run(pipe, screen):
    device = Device(pipe, screen)
    try:
        # Only short-circuit a complete launch request, never a compound task.
        request = re.fullmatch(r"(?:mở|open)\s+(?:(?:ứng dụng|app)\s+)?(.+?)[.!]?",
                               screen["goal"].strip(), re.IGNORECASE)
        if request:
            package = resolve_launcher(screen.get("apps", []), request[1])
            if package:
                if device.current_package() != package:
                    device.act("open_app", app=package)
                if device.current_package() == package:
                    return {"op": "done", "text": "Đã mở " + request[1]}
        if screen.get("continuous") is True and screen.get("extractRoute") is True:
            route = route_slots(screen["goal"])
            if route:
                device.refresh(route)
        agent = make_agent(device)
        for _ in agent.iter_run(screen["goal"]):
            pass
    except CalendarCreated as event:
        return {"op": "done", "text": f"Đã tạo lịch {event}"}
    except NeedsHuman as exc:
        messages = {
            "low_confidence": "DMA chưa chắc chắn về thao tác",
            "sensitive": "Thao tác nhạy cảm",
            "question": "DMA cần thêm thông tin",
            "unsupported_target": "Không xác định được phần tử",
            "unverified_action": "Cần kiểm tra thao tác vừa thực hiện",
        }
        reason = str(exc)
        return {
            "op": "blocked",
            "needsHuman": True,
            "text": messages.get(reason, "Cần tiếp quản"),
            "reason": reason if reason in messages else "other",
        }
    if agent.outcome in ("answered", "finished"):
        return {"op": "done", "text": agent.answer or "DMA đã hoàn thành"}
    return {"op": "blocked", "needsHuman": True, "text": "DMA chưa xác minh hoàn thành"}
