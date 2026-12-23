"""One Pro process per phone task. Only Android can dispatch an action."""

import asyncio
import multiprocessing
import os
import sys
import tempfile
import threading
import time
import uuid
from multiprocessing.connection import wait
from pathlib import Path
from types import SimpleNamespace

MODE = os.environ.get("PHONE_MODE", "pro")


def translate(screen, name, args):
    if name == "press_key" and args["key"].lower() == "back":
        return {"op": "back"}
    if name == "manage_app" and args["action"] == "launch":
        wanted = args["app_name"].casefold()
        matches = [
            app.partition(" = ")[0]
            for app in screen["apps"]
            if wanted in app.casefold().split(" = ")
        ]
        if len(matches) == 1:
            return {"op": "open", "text": matches[0]}
    if name == "swipe":
        x, y = args["start"]
        dx, dy = args["end"][0] - x, args["end"][1] - y
        if abs(dy) <= abs(dx):
            return None
        op, flag = ("scroll_down" if dy < 0 else "scroll_up"), "scroll"
    elif (
        name in ("click", "input_text")
        and args.get("times", 1) == 1
        and args.get("target")
    ):
        x, y = args["target"]
        op, flag = ("tap", "click") if name == "click" else ("type", "edit")
    else:
        return None
    x, y = x * screen["width"] / 1000, y * screen["height"] / 1000
    hits = []
    for row in screen["tree"]:
        l, t, r, b = map(int, row["bounds"].split())
        if row.get(flag) and l <= x < r and t <= y < b:
            hits.append(((r - l) * (b - t), row["id"], row))
    hits.sort()
    if not hits or len(hits) > 1 and hits[0][0] == hits[1][0]:
        return None
    cmd = {"op": op, "target": hits[0][1]}
    if op == "type":
        if hits[0][2].get("text") and not args.get("clear_exist"):
            return None
        cmd["text"] = args["text"]
    return cmd


class Phone:
    started = True

    def __init__(self, pipe, screen):
        self.pipe = pipe
        self.screen = screen

    def refresh(self, cmd):
        self.pipe.send(cmd)
        if not self.pipe.poll(90):
            raise asyncio.CancelledError
        self.screen = self.pipe.recv()

    async def get_screen_data(self):
        return SimpleNamespace(
            screenshot_base64=self.screen["image"],
            ui_elements=[],
            width=self.screen["width"],
            height=self.screen["height"],
            platform="android",
        )

    async def screenshot_b64(self, timeout=None):
        self.refresh({"op": "observe"})
        return self.screen["image"]

    async def call(self, name, args):
        if name == "wait_for_delay":
            await asyncio.sleep(min(10, max(0, args["time_in_ms"] / 1000)))
            self.refresh({"op": "observe"})
            return SimpleNamespace(ok=True, message="")
        cmd = translate(self.screen, name, args)
        if not cmd:
            return SimpleNamespace(
                ok=False, message="Unsupported or ambiguous Android target"
            )
        cmd["receipt"] = uuid.uuid4().hex
        self.refresh(cmd)
        last = (self.screen["history"] or [{}])[-1]
        if last.get("receipt") != cmd["receipt"]:
            raise asyncio.CancelledError
        return SimpleNamespace(
            ok=last.get("result") == "accepted", message=last.get("result", "")
        )


async def run(phone):
    from pfit_runtime import component
    DataEngine = component("data_engine.engine").DataEngine
    State = component("graph.state").State

    from pro_runtime import build_graph

    data = phone.screen
    ctx, graph = await build_graph(data["width"], data["height"])
    ctx._active_driver = ctx.action_session = phone
    ctx.execution_setup.traces_path = Path.cwd()
    ctx.data_engine = DataEngine(ctx=ctx)
    ctx.data_engine.start_session(data["goal"])
    state = await graph.ainvoke(
        State.initial(data["goal"]), config={"recursion_limit": 1000000000}
    )
    outcome = state.get("run_outcome") or {}
    return outcome.get("task_status") == "completed"


def internal_only(event, args):
    ports = (18701, 18192) if MODE == "dma" else (18191,)
    if event == "socket.connect" and args[1] not in [
        ("127.0.0.1", port) for port in ports
    ]:
        raise PermissionError("Only the internal inference endpoint is permitted")


def worker(pipe, screen, directory):
    os.chdir(directory)
    sys.addaudithook(internal_only)
    with open(os.devnull, "w") as sink:
        os.dup2(sink.fileno(), 1)
        os.dup2(sink.fileno(), 2)
        if MODE == "dma":
            from dma_phone import run as dma_run

            try:
                result = dma_run(pipe, screen)
            except asyncio.CancelledError:
                result = {
                    "op": "blocked",
                    "needsHuman": True,
                    "text": "DMA cần bạn tiếp quản",
                }
            pipe.send(result)
            return
        if asyncio.run(run(Phone(pipe, screen))):
            pipe.send({"op": "done", "text": "Pro đã hoàn thành"})
        else:
            pipe.send(
                {
                    "op": "blocked",
                    "needsHuman": True,
                    "text": "Pro chưa xác minh hoàn thành",
                }
            )


class Task:
    def __init__(self, data):
        self.identity = data["task"], data["goal"]
        self.turn = 0
        self.folder = tempfile.TemporaryDirectory()
        ctx = multiprocessing.get_context("spawn")
        self.pipe, child = ctx.Pipe()
        self.process = ctx.Process(
            target=worker, args=(child, data, self.folder.name), daemon=True
        )
        self.process.start()
        child.close()
        self.waiting = False
        self.cleanup_lock = threading.Lock()
        threading.Thread(target=self.clean_after_exit, daemon=True).start()

    def clean_after_exit(self):
        # A phone may disconnect without a final request (Take Over).
        wait([self.process.sentinel])
        with self.cleanup_lock:
            self.folder.cleanup()

    def close(self):
        self.pipe.close()
        if self.process.is_alive():
            self.process.kill()
        self.process.join()
        self.clean_after_exit()


# Serialized by the bridge's single-device BUSY lock.
active = None


def step(data):
    global active
    if data.get("mode") != MODE or MODE not in ("pro", "dma"):
        raise ValueError("Pro only")
    snapshot = tuple(data.get(k) for k in ("package", "tree", "width", "height"))
    if data["turn"] == 0:
        if active:
            active.close()
        active = Task(data)
    elif (
        not active
        or active.identity != (data["task"], data["goal"])
        or active.turn != data["turn"]
    ):
        raise ValueError("Stale Pro turn")
    elif not active.waiting:
        active.pipe.send(data)
    if not active.waiting:
        active.snapshot = snapshot
        active.deadline = time.monotonic() + 180
    active.turn += 1
    try:
        remaining = active.deadline - time.monotonic()
        if remaining <= 0:
            raise TimeoutError
        if not active.pipe.poll(min(35, remaining)):
            # Preserve this graph invocation. Polls must never count as receipts.
            active.waiting = True
            return {
                "op": "observe",
                "mode": MODE,
                "task": data["task"],
                "turn": data["turn"],
            }
        cmd = active.pipe.recv()
        if active.waiting and snapshot != active.snapshot and cmd["op"] != "observe":
            cmd = {"op": "blocked", "needsHuman": True, "text": "Màn hình đã thay đổi"}
        active.waiting = False
    except (TimeoutError, EOFError):
        cmd = {"op": "blocked", "needsHuman": True, "text": "Agent không phản hồi"}
    if cmd["op"] in ("blocked", "done"):
        active.close()
        active = None
    return dict(cmd, mode=MODE, task=data["task"], turn=data["turn"])
