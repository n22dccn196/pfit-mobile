# Cache prototype results

Implemented an offline Python host prototype for session-scoped model mapping/repacking reuse and projector output reuse. Mapping identity includes model digest, runtime version, and CPU feature string. Projector identity includes SHA-256 of exact screen bytes, preprocessing identity, and model digest.

## Measured

- Host unit tests: 3 passed (`python3 -m unittest discover -s offline/p0/Cache -v`).
- Same mapping identity and same exact image/preprocessing/model hit the cache.
- Changing screen bytes, preprocessing identity, or model digest recomputes projector output.
- Mapping identity change causes a new mapping; `clear()` drops session cache state.

## Limits and pending

- This Python prototype does not change JNI, APK, or production inference code. It does not demonstrate device latency or RSS savings.
- No device run was performed; adb was prohibited. `device.sh` was not present in the inspected phone_voice shell-script inventory.
- KV reuse across screens is unsafe: OPTIMIZATION.md notes attention type 1 permits state tokens to attend to later tokens. A changed screen can alter the full context and invalidate hidden states; cache only exact projector output under exact input/config/model identity.
- Real integration must ensure model digest covers all weights and preprocessing identity covers resize, color conversion, normalization, and orientation. Session lifetime and memory limits need device validation.
