#include <jni.h>

extern "C" int dma_fixture_infer(const char *, const char *, const char *, bool);

extern "C" JNIEXPORT jint JNICALL
Java_vn_e07_voice_offline_DmaRuntime_nativeInfer(JNIEnv *env, jclass,
    jstring directory, jstring input, jstring output, jboolean repack) {
  const char *dir = env->GetStringUTFChars(directory, nullptr);
  if (!dir) return 1;
  const char *in = env->GetStringUTFChars(input, nullptr);
  const char *out = in ? env->GetStringUTFChars(output, nullptr) : nullptr;
  int rc = out ? dma_fixture_infer(dir, in, out, repack == JNI_TRUE) : 1;
  if (out) env->ReleaseStringUTFChars(output, out);
  if (in) env->ReleaseStringUTFChars(input, in);
  env->ReleaseStringUTFChars(directory, dir);
  return rc;
}
