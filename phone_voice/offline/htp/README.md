# Sony QNN HTP validation status

## Device and artifacts

- `SONY_SERIAL`: Sony XQ-DQ44, Snapdragon 8 Gen 2 / SM8550, Android API 35.
- Existing `out/htp/qnn.aar`: Qualcomm QNN runtime 2.34.0.
- Existing `out/htp/ort.aar`: ONNX Runtime Android 1.22.0. It contains `libonnxruntime.so`, but no QNN EP registration API or provider library. `qnn.aar` contains the QNN backend libraries, but no ORT provider bridge.
- `out/htp/compat-1.24.1-qnn2.42/`: fetched ORT Android 1.24.1, Qualcomm `onnxruntime-android-qnn` 2.3.0, and `qnn-runtime` 2.42.0. The plugin AAR contains `libonnxruntime_providers_qnn.so`; 2.0.0 is not published. These artifacts are ignored under `out/` and are not committed.

## Validation result

The original 1.22.0/2.34.0 pair cannot execute QNN through ONNX Runtime: the provider bridge is missing. The recovered 1.24.1/2.42.0 pair has the bridge, but no Android app/runner or SDK build chain is present in this checkout, and no native artifacts can be registered with the already-installed app from an `adb shell` probe. Consequently no DMA MatMul model was run on HTP, CPU fallback was not disabled in a real session, and no device accuracy or operator placement result is claimed.

The next executable step is to package the three compatible AARs in an Android test app, register `libonnxruntime_providers_qnn.so` with `OrtEnvironment.registerExecutionProviderLibrary`, select HTP, disable CPU fallback, and run a small quantized DMA MatMul model against its CPU reference. Provider registration alone is not evidence that the MatMul was placed on HTP; collect ORT profiling or QNN logs and verify the full graph placement.
