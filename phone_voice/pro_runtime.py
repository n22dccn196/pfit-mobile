"""Construct the original Pro graph in a dedicated phone worker."""

from pfit_runtime import component, context_type

VisualStepSummarizer = component("agents.flash.summarizer").VisualStepSummarizer
LLMConfig = component("config.llm").LLMConfig
LLMConfigUtils = component("config.llm").LLMConfigUtils
LLMWithFallback = component("config.llm").LLMWithFallback
PFITContext = context_type()
DeviceContext = component("context").DeviceContext
DevicePlatform = component("context").DevicePlatform
ExecutionSetup = component("context").ExecutionSetup
get_graph = component("graph.graph").get_graph


class PhoneUtils(LLMConfigUtils):
    """The shared Pro memory service requests this additional utility role."""

    summarizer: LLMWithFallback


async def build_graph(width, height):
    model = {"provider": "openai", "model": "Qwen4-35B-A3B-FP8", "temperature": 0}
    # The upstream runtime requires a secondary model. Keep every attempt on the same GPU.
    route = dict(**model, fallback=model)
    config = LLMConfig(
        utils=PhoneUtils(**{name: route for name in PhoneUtils.model_fields}),
        **{name: route for name in LLMConfig.model_fields if name != "utils"},
    )
    ctx = PFITContext(
        device=DeviceContext(
            host_platform="LINUX",
            mobile_platform=DevicePlatform.ANDROID,
            device_id="phone-bridge",
            device_width=width,
            device_height=height,
        ),
        execution_setup=ExecutionSetup(
            enable_committee=False,
            video_recording_tools_enabled=False,
            disable_device_probes=True,
        ),
        llm_config=config,
    )
    ctx.step_memory = VisualStepSummarizer(ctx)
    graph = await get_graph(ctx)
    operator = graph.nodes["operator"].bound.afunc
    excluded = {"run_adb_command", "manage_task", "ask_explorer"}
    operator.tools[:] = [tool for tool in operator.tools if tool.name not in excluded]
    return ctx, graph
