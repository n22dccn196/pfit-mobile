# GPU and NNAPI feasibility

## Host build

Built `probe.cpp` with NDK r27c for `aarch64-linux-android29`, linking Vulkan and NNAPI. The executable is an Android arm64 device probe; it cannot execute on this Linux host. No adb or device interaction was performed.

## Available device evidence

`../CPU/device-capability.txt` records an SM-X110 / MT6789 (Mali) with Vulkan compute feature and Vulkan 1.2. The listed extension data reports shaderFloat16 and shaderInt8 as unsupported. This establishes advertised Vulkan compute capability, not successful ggml Vulkan execution or operator performance.

## NNAPI

Android NNAPI device enumeration is compiled into the probe. Runtime NNAPI device names/count and operator execution remain pending device owner execution. Android 15 marks NNAPI deprecated per the optimization notes; feasibility for DMA remains unproven.

Run `device.sh /data/local/tmp/p0-gpu-probe` on the device after copying the generated executable. This check reports Vulkan loader extension enumeration and NNAPI device 0 metadata. No ggml backend or representative operator timing has been measured.
