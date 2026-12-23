# DMA-2B on Android ARM64

The APK includes DmaRuntime and libdma2b.so. The Java worker calls the same
ggml inference implementation as the standalone probe. The JNI path uses
explicit filenames, serializes access to shared tensors and releases the
mapping and file descriptor after each call. Closing the runtime prevents
new requests. It does not interrupt a native call already in progress.

From phone_voice, prepare the pinned ggml b6000 source and packed reference
files as in README.md. Use Android NDK r27c for Linux x86_64 in
out/android-ndk-r27c or set ANDROID_NDK_HOME. CMake and Ninja must be in
PATH or out/et/env/bin. Build and run the test with a connected ARM64
Android 14 device supporting FP16 and dot product instructions.

```bash
bash offline/native/android.sh
ANDROID_SERIAL=TAB_SERIAL bash offline/native/check_jni.sh
```

The test verifies the input hashes and stages approximately 1.1 GB in a
temporary directory on the device. Android app_process loads the Java
worker and native library. A separate readout executable scores the hidden
output. Expected compact-guided labels are click and target 13. The test
never dispatches the predicted action.

The APK does not contain the model weights. Live use still requires model
provisioning in app-private storage, live observation and guide encoding,
action decoding and a stale-screen check before executing a prediction.
The phone service currently passes guide hints to the existing planner in
task memory. Its native shortcuts do not need that planner. The fixture
does not establish that an unfamiliar task can run offline.
