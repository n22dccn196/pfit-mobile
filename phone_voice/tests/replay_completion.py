"""Run with PFIT venv. Replay a redundant tap with positive visual verdict."""
import asyncio
from unittest.mock import patch, AsyncMock
from langchain_core.messages import AIMessage
from langchain_openai import ChatOpenAI
from pfit_runtime import component
FlashRunner = component("agents.flash.runner").FlashRunner
from agent import decide, TOOL

async def replay(op, verdict, action=None, **extra):
    video = "com.google.android.youtube"
    data = dict(goal="Mở YouTube", package=video, apps=[], tree=[dict(id=0,text="YouTube")],
                history=[dict(op=op, result="accepted", text=video) if op else {"result":"cancelled: screen changed before action"}])
    data.update(extra)
    tap = AIMessage(content="",tool_calls=[dict(name=TOOL["name"],args=action or dict(op="tap",target=0),id="1")])
    with patch.object(ChatOpenAI,"ainvoke",new=AsyncMock(return_value=AIMessage(content=verdict))), \
         patch.object(FlashRunner,"_invoke_model",new=AsyncMock(return_value=tap)):
        return await decide(data,b"jpeg","offline")

async def navigation():
    screen = dict(package="com.google.android.apps.maps", goal="Tìm Landmark 81",
                  tree=[dict(id=0,text="Landmark 81",click=True)])
    action = await replay("type", "CONTINUE", action=dict(op="tap", target=0,
                          write=False, record="Landmark 81"), **screen)
    steps = [action["op"]]
    if action.get("write"):
        for _ in range(3):
            check = await replay("tap", "UNKNOWN", pending="maps/landmark 81", **screen)
            steps.append(check["op"])
    else:
        steps.append((await replay("tap", "DONE Đã tìm thấy", **screen))["op"])
    assert steps == ["tap", "done"], steps
    assert "record" not in action
    for flag in ({}, {"write": False}):
        result = await replay("tap", "CONTINUE", action=dict(op="tap", target=0,
                              record="place", **flag), **screen)
        assert not result["write"] and "record" not in result
    save = await replay("tap", "CONTINUE", action=dict(op="tap", target=0,
                        write=True, record="meeting"))
    assert save["write"] and save["record"] == "meeting"

async def repeated_exit():
    pkg = "org.example.reader"
    launch = dict(op="open", text=pkg, result="accepted")
    back = dict(op="back", result="accepted")
    async def propose(history, package=pkg):
        return await replay(None, "CONTINUE", action=dict(op="back"),
                            goal="Find page layout", package=package, history=history)
    assert (await propose([launch]))["op"] == "back"
    assert (await propose([launch, back, launch]))["op"] == "blocked"
    assert (await propose([launch, back, launch], "other"))["op"] == "back"
    assert (await propose([launch, back, launch, dict(op="tap", result="accepted")]))["op"] == "back"

async def pane_actions():
    row = dict(id=0, parent=-1, role="LinearLayout", click=True, pane="left")
    label = dict(id=1, parent=0, role="TextView", text="Section", pane="left")

    async def tap(node, **attrs):
        return await replay("open", "CONTINUE", action=dict(op="tap", target=1, **attrs),
                            tree=[row, node])

    assert (await tap(label))["target"] == 0
    assert (await tap(dict(label, click=True)))["target"] == 1
    assert (await tap(dict(label, pane="right")))["target"] == 1
    assert (await tap(dict(label, parent=-1)))["target"] == 1
    assert (await tap(label, write=True))["target"] == 1
    result = await replay("open", "CONTINUE", action=dict(op="scroll_down", target=1),
                          tree=[row, dict(label, scroll=True)])
    assert result["target"] == 1


async def evidence_replay():
    # Only an independent verdict can finish a task, even if the planner declares success.
    cases = [
        ("Open Reader", [dict(id=0, text="Reader")]),
        ("Search for example", [dict(id=0, text="example", edit=True)]),
        ("Calculate 125 times 36", [dict(id=0, text="125 × 36")]),
        ("Show Display settings", [dict(id=0, pane="left", text="Display"),
                                   dict(id=1, pane="right", text="Connections")]),
    ]
    for goal, tree in cases:
        result = await replay("tap", "CONTINUE", action=dict(op="done"),
                              goal=goal, tree=tree)
        assert result["op"] == "wait", goal
    for answer in ("DONE kết quả", "DONE: kết quả"):
        result = await replay("tap", answer, action=dict(op="back"))
        assert result["op"] == "done" and result["text"] == "kết quả"


async def main():
    await evidence_replay()
    await pane_actions()
    await repeated_exit()
    await navigation()
    for op in ("open","wait","tap","back",None):
        actual = await replay(op,"DONE Đã mở YouTube")
        print(op, actual)
        assert actual["op"] == "done", "extra action after success"
        assert (await replay(op,"CONTINUE"))["op"] == "tap"
    for verdict in ("DONE", "DONE\nĐã mở", "DONE: Đã mở"):
        assert (await replay("open", verdict, action=dict(op="done")))["op"] == "done", verdict
    for verdict in ("CONTINUE", "UNKNOWN", "DONEISH", "NOT DONE"):
        assert (await replay("open", verdict, action=dict(op="done")))["op"] == "wait", verdict
    for verdict in ("DONE", "DONE ok", "CONTINUE", "UNKNOWN"):
        result = await replay("tap", verdict, pending="calendar")
        assert result["op"] == "wait", result
    for verdict in ("APPLIED", "REJECTED"):
        result = await replay("tap", verdict, pending="calendar")
        assert result["writeResult"] == verdict.lower() and result["op"] == "wait"

if __name__ == "__main__":
    asyncio.run(main())
