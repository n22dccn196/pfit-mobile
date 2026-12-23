# Sony XQ-DQ44, Android SDK 35

Run `ANDROID_SERIAL=<serial> bash offline/p0/GPU/check_fc.sh` from phone_voice with NDK r27c.
One deterministic FP32 fully connected operation, 8 × 2048 inputs and 256 outputs per row, zero bias.
All 2048 outputs checked against scalar CPU sums. The two timing windows differ and exclude setup.
These probes establish operator execution only. DMA Q4_0 was not run on Vulkan or an NPU.

```
devices=1
nnapi-reference type=2 FC cold_compute_ms=1.796 max_abs_error=0 PASS
Adreno (TM) 740
Vulkan FC submit_wait_ms=18.196 max_abs_error=0
```

Only the reference CPU was exposed through NNAPI. Other vendor interfaces were not tested.

## CPU NEON reduced input

The original compact-guided fixture used width 352 and 32 candidate apps.
Run fixture.py with compact-small-guided for width 224 and eight apps, retaining 48 UI elements.
The private JNI harness used the same library as the original Sony run and staged the new input
and head under compact-guided filenames. The on-device readout and desktop decode both selected
click 13. The desktop decoder returned (1028, 614). No UI dispatch. One trial per configuration,
different run times and uncontrolled clock speeds. No causal speed claim.

```
projector sec=2.50525 peak_kib=198652 rss_kib=198652
finished sec=105.788 peak_kib=304008 rss_kib=152384
JNI output bytes=19759104
action click 0.99851
target 13 0.967821
compact-small-guided 2412 tokens
 ```

## Full compact-guided inference with Vulkan Q4_0

The stock ggml b6000 Vulkan pipeline failed during shader pipeline creation on this
Adreno 740 with ErrorUnknown, including the small variant. The isolated alternative
uses q4.comp with 32 by 32 output tiles and FP32 accumulation. CPU NEON computes
attention. All packed linear calls use the GPU. The timer for these calls includes
synchronous transfers and waiting for completion. Other operators run on CPU.

From phone_voice, first prepare the original compact-guided fixture, readout and
Android ggml archives following offline/native/README.md and offline/native/android.sh.
Then run these commands with the Android 14 NDK target and an ARM64 test device.

```bash
bash offline/p0/GPU/build_dma.sh
ANDROID_SERIAL=<serial> bash offline/p0/GPU/run_dma.sh
```

[Device run and FP32 comparison](sony-vk.txt) recorded 1,115 Vulkan dispatches in
46.6389 s and 73.0797 s overall to hidden output. Peak process RSS was 406,464 KiB.
The [CPU NEON reference](../CPU/sony-xq-dq44.txt) took 73.6435 s at 306,128 KiB.
One observation each, with uncontrolled clocks and thermal state. No demonstrated
speed advantage. Both selected click 13 at (1028, 614). Desktop decoding checked
geometry. Timings exclude input generation, file staging and desktop decoding.
No action was dispatched. Test builds only. No APK changes.
