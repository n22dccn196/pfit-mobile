import asyncio

from pro_runtime import build_graph


async def check():
    ctx, graph = await build_graph(800, 1340)
    assert {
        "planner",
        "operator",
        "perception",
        "validator",
        "exit_settlement",
    } <= graph.nodes.keys()
    tools = {tool.name for tool in graph.nodes["operator"].bound.afunc.tools}
    assert not tools.intersection({"run_adb_command", "manage_task", "ask_explorer"})
    from pfit_runtime import component
    _get_llm = component("services.llm")._get_llm

    for role in ("planner", "operator"):
        for fallback in (False, True):
            client = _get_llm(ctx, role, use_fallback=fallback)
            assert client.openai_api_base == "http://127.0.0.1:18191/v1"
            assert client.model_name == "Qwen4-35B-A3B-FP8"


asyncio.run(check())
