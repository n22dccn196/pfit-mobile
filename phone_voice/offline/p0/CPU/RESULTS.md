# P0 CPU attention experiment

## Device capability evidence

Collected on 2026-12-23 from authorized ADB serial `TAB_SERIAL` (Galaxy Tab A9 SM-X110, MT6789/MT8781, Android SDK 36). Vulkan is exposed (`ro.hardware.vulkan=mali`, Android Vulkan compute feature, Vulkan API 1.3 reported by `cmd gpu vkjson`). This establishes a Vulkan driver, not ggml operator support or usable DMA execution. `service list` exposes no neuralnetworks service; NNAPI/NPU execution is unverified. See `device-capability.txt`.

## Attention benchmark

Pending. The repository script writes under the live `out/native` tree and does not pin adb to the authorized serial. A private-copy run is needed before recording measured results.

## Full-runtime outcome

Pending. Baseline reference: 337.651 s, peak RSS 286,568 KiB, click target 13. No full-runtime NEON result is claimed yet.
