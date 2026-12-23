# DMA input token reduction: host results

Scope: offline fixtures only. No ADB or device command was run; production JNI/APK and decision authority were not changed.

## Measured from existing host artifacts

`compare_inputs.py` parses each `out/native/*.input` header and token ID sequence. The existing `offline/native/cpu.json` provides the corresponding CPU decision output. On the single stored example:

| Mode | Tokens | Delta vs compact-guided | Action | Target | Match to compact-guided |
|---|---:|---:|---|---:|---|
| compact-guided | 2,689 | 0 | click | 13 | baseline |
| compact-goal | 2,675 | -14 (-0.52%) | click | 13 | yes |
| guided | 5,439 | +2,750 | click | 13 | yes |
| goal | 5,425 | +2,736 | click | 13 | yes |

This shows the compact-goal variant saves 14 tokens on this fixture while the stored CPU output retains the same action and target. It does not establish decision equivalence across screens or reliable app coverage. No model rerun or latency measurement was possible from these inputs alone.

## Pending on CPU owner device

Run `ANDROID_SERIAL=<authorized-device> bash offline/p0/Tokens/device.sh` from `phone_voice` to execute the existing compact-guided native path and compare its output. The script does not alter APK/JNI. The compact-goal input has no corresponding `.head` or native hidden-state evaluation in the available artifacts, so its native action/target verification remains pending. Also pending: multiple screens, app shortlist recall, small text/tap location, and latency/RSS on device.
