#include <onnxruntime_cxx_api.h>
#include <iostream>
#include <vector>
#include <cmath>

int main(int argc, char** argv) {
  try {
    if (argc != 3) { std::cerr << "usage: qnn_probe <provider.so> <model.onnx>\n"; return 2; }
    Ort::Env env(ORT_LOGGING_LEVEL_VERBOSE, "qnn-sm8550-probe");
    env.RegisterExecutionProviderLibrary("QNN", argv[1]);
    auto devices = env.GetEpDevices();
    std::cout << "registered_ep_devices=" << devices.size() << "\n";
    for (const auto& d : devices) std::cout << "ep=" << d.EpName() << "\n";
    Ort::SessionOptions opts;
    opts.AddConfigEntry("session.disable_cpu_ep_fallback", "1");
    opts.EnableProfiling("/data/local/tmp/qnn-profile");
    std::vector<Ort::ConstEpDevice> qnn; for (const auto& d : devices) if (std::string(d.EpName()) == "QNN") qnn.push_back(d);
    if (qnn.empty()) throw std::runtime_error("QNN device not registered");
    opts.AppendExecutionProvider_V2(env, qnn, {{"backend_type", "htp"}, {"htp_arch", "73"}, {"profiling_level", "basic"}});
    Ort::Session session(env, argv[2], opts);
    std::cout << "inputs=" << session.GetInputCount() << " outputs=" << session.GetOutputCount() << "\n";
    auto in_name = session.GetInputNameAllocated(0, Ort::AllocatorWithDefaultOptions());
    auto out_name = session.GetOutputNameAllocated(0, Ort::AllocatorWithDefaultOptions());
    std::vector<uint8_t> x = {1,2,3,4};
    std::array<int64_t,2> shape{1,4};
    auto mem = Ort::MemoryInfo::CreateCpu(OrtArenaAllocator, OrtMemTypeDefault);
    auto input = Ort::Value::CreateTensor<uint8_t>(mem, x.data(), x.size(), shape.data(), shape.size());
    const char* in_names[] = {in_name.get()}; const char* out_names[] = {out_name.get()};
    auto output = session.Run(Ort::RunOptions{nullptr}, in_names, &input, 1, out_names, 1);
    auto* y = output[0].GetTensorMutableData<uint8_t>();
    
    std::cout << "result=" << y[0] << "," << y[1] << "," << y[2] << "," << y[3] << "\n";
    if (y[0]!=2 || y[1]!=4 || y[2]!=6 || y[3]!=8) return 3;
    std::cout << "numerical_check=PASS\n";
    return 0;
  } catch (const Ort::Exception& e) { std::cerr << "ORT_ERROR: " << e.what() << "\n"; return 1; }
}
