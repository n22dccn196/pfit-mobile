# DMA Plan · Tab A9 · 2026-12-22

Trial directory on Ubuntu is /srv/mobile-agent/runs/dma-q4-test-1222.
The existing BF16 service on 8700 was stopped when idle. Trial endpoints
are independent and do not serve its clients. Units are transient. After
a reboot, check for other GPU users and confirm the stock service is idle
and stopped before launching a trial.

## Reproducing the deployment

- Use the existing DMA stock release and checkpoint specified in start.sh.
  Stage start.sh and quant.py in the private trial directory. Put
  bitsandbytes 0.51.0 in lib with pip --target and --no-deps. Stage the
  verified llama.cpp b13602 Ubuntu CUDA 12.8 binaries and matching runtime
  libraries under llama/. Place the Qwen3VL Instruct Q4_K_M GGUF files
  in the trial directory. Do not write downloads to the nearly full root volume.
- Generate a private random hex token file named token on Ubuntu. Copy it
  securely to private/dma.token on the bridge. In private/dma.env set
  DMA_API_TOKEN=$(cat private/dma.token) and DMA_PLANNER=dma-plan-4b
  (dma-plan-2b for A). Keep both files mode 0600. Never commit these files.
- From that Ubuntu directory, run bash start.sh B check, then launch
  bash start.sh B dma and bash start.sh B llm as separate user services
  dma-trial-dma and dma-trial-llm, in that order. Wait for /health at each
  loopback port (18701 then 18192). Stop both before changing variant.
  A and B use the same apps, 720-pixel DMA input and VA contract.
- The bridge uses e07-dma-link to forward both loopback ports and
  e07-voice-v3 to run serve.sh. Restart the bridge after changing variant.
  The runtime needs the E07 source tree next to ai-backend. Agent and
  planner SHA-256 at test time were
  d82b516c31d202d0811a46af0281c6d32f303f8c515e5e0b7f51c75d7d35bc88 and
  3ec836b7fecb4042855090e4e9dd88405444167a3ea0494f467f8d392352af15.

## Measurements

Only the language feed-forward matrices (1,132,462,080 weights) were
converted. BF16 remains the load dtype reported by /health. The planner
uses the language portion of Qwen3-VL. No vision projector was loaded.

| Trial | Free VRAM after paired calls | Planner median wall ms | DMA median model ms | Synthetic planner / DMA |
|---|---:|---:|---:|---|
| A · INT8 and 2B | 2681 MiB | 469 | 368 | scroll / click |
| B · NF4 and 4B | 1931 MiB | 606 | 337 | local_goal / click |

Each row repeats one synthetic button screen ten times. The two calls
run concurrently with a fixed DMA instruction. They measure co-residency
and contention. They do not measure end-to-end accuracy or peak memory.

In the Android counter trial A scrolled and stopped. Before adding JSON
constraints it emitted an invalid action. B tapped once, then requested
another tap with low confidence. The initial bridge stopped on that request.
On the final APK (SHA-256 5cc7ec5e3e9a9c047d4f8a0818898934c8cc80c56bfdde25b3983d83bd4c7027)
the approval panel appeared and Stop left count=1. This required intervention.
Only B was retested with the new approval panel. No unattended pass claimed.
