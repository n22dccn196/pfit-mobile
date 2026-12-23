// Run one deterministic FP32 fully connected layer on each Android NNAPI
// device. Explicit device selection disallows the NNAPI framework's CPU
// fallback.
#include <android/NeuralNetworks.h>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <memory>
#include <vector>
#define CHECK(expr)                                                            \
  do {                                                                         \
    int rc = (expr);                                                           \
    if (rc) {                                                                  \
      printf("%s failed=%d\n", #expr, rc);                                     \
      return false;                                                            \
    }                                                                          \
  } while (0)
using namespace std;
bool trial(ANeuralNetworksDevice *dev) {
  constexpr uint32_t b = 8, d = 2048, o = 256;
  uint32_t in[] = {b, d}, w[] = {o, d}, bias[] = {o}, out[] = {b, o};
  ANeuralNetworksOperandType types[] = {
      {ANEURALNETWORKS_TENSOR_FLOAT32, 2, in, 0, 0},
      {ANEURALNETWORKS_TENSOR_FLOAT32, 2, w, 0, 0},
      {ANEURALNETWORKS_TENSOR_FLOAT32, 1, bias, 0, 0},
      {ANEURALNETWORKS_INT32, 0, nullptr, 0, 0},
      {ANEURALNETWORKS_TENSOR_FLOAT32, 2, out, 0, 0}};
  ANeuralNetworksModel *m;
  CHECK(ANeuralNetworksModel_create(&m));
  unique_ptr<ANeuralNetworksModel, decltype(&ANeuralNetworksModel_free)> model(
      m, ANeuralNetworksModel_free);
  for (auto &t : types)
    CHECK(ANeuralNetworksModel_addOperand(m, &t));
  vector<float> x(b * d), weight(o * d), biases(o), y(b * o);
  for (int i = 0; i < b * d; i++)
    x[i] = (int(i % 11) - 5) / 16.f;
  for (int i = 0; i < o * d; i++)
    weight[i] = (int(i % 17) - 8) / 32.f;
  int none = 0;
  CHECK(ANeuralNetworksModel_setOperandValue(m, 1, weight.data(),
                                             weight.size() * 4));
  CHECK(ANeuralNetworksModel_setOperandValue(m, 2, biases.data(), o * 4));
  CHECK(ANeuralNetworksModel_setOperandValue(m, 3, &none, 4));
  uint32_t args[] = {0, 1, 2, 3}, result = 4;
  CHECK(ANeuralNetworksModel_addOperation(m, ANEURALNETWORKS_FULLY_CONNECTED, 4,
                                          args, 1, &result));
  CHECK(ANeuralNetworksModel_identifyInputsAndOutputs(m, 1, args, 1, &result));
  CHECK(ANeuralNetworksModel_finish(m));
  bool ok = false;
  const ANeuralNetworksDevice *list[] = {dev};
  CHECK(ANeuralNetworksModel_getSupportedOperationsForDevices(m, list, 1, &ok));
  if (!ok) {
    puts("FC unsupported");
    return false;
  }
  ANeuralNetworksCompilation *c;
  CHECK(ANeuralNetworksCompilation_createForDevices(m, list, 1, &c));
  unique_ptr<ANeuralNetworksCompilation,
             decltype(&ANeuralNetworksCompilation_free)>
      comp(c, ANeuralNetworksCompilation_free);
  CHECK(ANeuralNetworksCompilation_finish(c));
  ANeuralNetworksExecution *e;
  CHECK(ANeuralNetworksExecution_create(c, &e));
  unique_ptr<ANeuralNetworksExecution, decltype(&ANeuralNetworksExecution_free)>
      execution(e, ANeuralNetworksExecution_free);
  CHECK(
      ANeuralNetworksExecution_setInput(e, 0, nullptr, x.data(), x.size() * 4));
  CHECK(ANeuralNetworksExecution_setOutput(e, 0, nullptr, y.data(),
                                           y.size() * 4));
  auto start = chrono::steady_clock::now();
  CHECK(ANeuralNetworksExecution_compute(e));
  double ms =
      chrono::duration<double, milli>(chrono::steady_clock::now() - start)
          .count();
  float err = 0;
  for (int i = 0; i < b * o; i++) {
    float sum = 0;
    for (int j = 0; j < d; j++)
      sum += x[i / o * d + j] * weight[i % o * d + j];
    if (!isfinite(y[i]))
      return false;
    err = max(err, fabs(sum - y[i]));
  }
  printf("FC cold_compute_ms=%.3f max_abs_error=%g ", ms, err);
  return err < 0.001;
}
int main() {
  uint32_t n = 0;
  if (ANeuralNetworks_getDeviceCount(&n))
    return 1;
  printf("devices=%u\n", n);
  for (uint32_t i = 0; i < n; i++) {
    ANeuralNetworksDevice *dev;
    const char *name = "?";
    int32_t type = 0;
    if (ANeuralNetworks_getDevice(i, &dev))
      continue;
    ANeuralNetworksDevice_getName(dev, &name);
    ANeuralNetworksDevice_getType(dev, &type);
    printf("%s type=%d ", name, type);
    puts(trial(dev) ? "PASS" : "NO PASS");
  }
}
