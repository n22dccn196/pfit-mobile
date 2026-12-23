// Fixed single-frame DMA-2B research probe. Only accepts local pack.py
// fixtures.
#include "ggml-backend.h"
#include "ggml-cpu.h"
#include "ggml.h"
#include <algorithm>
#include <chrono>
#include <cmath>
#include <fcntl.h>
#include <fstream>
#include <iostream>
#include <map>
#include <mutex>
#include <stdexcept>
#include <sys/mman.h>
#include <sys/resource.h>
#include <thread>
#include <unistd.h>
#include <vector>
// Internal interface of pinned ggml b6000.
ggml_backend_buffer_type_t ggml_backend_cpu_repack_buffer_type();
bool repack;
using namespace std;
using V = vector<float>;
using Clock = chrono::steady_clock;
const auto start = Clock::now();
static_assert(sizeof(int) == 4 && sizeof(float) == 4 &&
              __BYTE_ORDER__ == __ORDER_LITTLE_ENDIAN__);
void require(bool valid) {
  if (!valid)
    throw runtime_error("invalid DMA tensor or fixture");
}
struct Weight {
  size_t offset;
  int rows, cols, packed;
};
map<string, Weight> weights;
char *base;
size_t bytes;
bool streaming;
int h, w, state;
vector<int> group;
V rope[3][2];
void report(string phase) {
  rusage r{};
  getrusage(RUSAGE_SELF, &r);
  ifstream stat("/proc/self/statm");
  long total = 0, resident = 0;
  stat >> total >> resident;
  cout << phase
       << " sec=" << chrono::duration<double>(Clock::now() - start).count()
       << " peak_kib=" << r.ru_maxrss
       << " rss_kib=" << resident * sysconf(_SC_PAGESIZE) / 1024 << endl;
  if (streaming)
    madvise(base, bytes, MADV_DONTNEED);
}
const float *param(string name) {
  auto a = weights.at(name);
  require(!a.packed);
  return reinterpret_cast<float *>(base + a.offset);
}
#ifdef DMA_VK
#include <arm_neon.h>
#include "../p0/GPU/vk_linear.hpp"
#endif
V linear(string name, const V &x, bool bias = false) {
  auto a = weights.at(name + ".weight");
  int n = x.size() / a.cols;
  require(n > 0 && x.size() == size_t(n * a.cols));
  V y(n * a.rows);
#ifdef DMA_VK
  if (a.packed) {
    gpu().run(a, x, y);
  } else
#endif
  {
    auto ctx = ggml_init({2 << 20, nullptr, true});
    auto mat = ggml_new_tensor_2d(ctx, a.packed ? GGML_TYPE_Q4_0 : GGML_TYPE_F32,
                                  a.cols, a.rows);
    ggml_backend_buffer_t buffer = nullptr;
    if (repack && a.packed) {
      auto type = ggml_backend_cpu_repack_buffer_type();
      buffer = ggml_backend_buft_alloc_buffer(type, ggml_nbytes(mat));
      if (!buffer || ggml_backend_tensor_alloc(
                         buffer, mat, ggml_backend_buffer_get_base(buffer)) !=
                         GGML_STATUS_SUCCESS)
        throw runtime_error("DMA buffer or input failure");
      ggml_backend_tensor_set(mat, base + a.offset, 0, ggml_nbytes(mat));
    } else
      mat->data = base + a.offset;
    auto src = ggml_new_tensor_2d(ctx, GGML_TYPE_F32, a.cols, n);
    src->data = const_cast<float *>(x.data());
    auto dst = ggml_mul_mat(ctx, mat, src);
    dst->data = y.data();
    auto graph = ggml_new_graph(ctx);
    ggml_build_forward_expand(graph, dst);
    auto plan = ggml_graph_plan(graph, 4, nullptr);
    vector<uint8_t> work(plan.work_size);
    plan.work_data = work.data();
    if (ggml_graph_compute(graph, &plan) != GGML_STATUS_SUCCESS)
      throw runtime_error("DMA buffer or input failure");
    if (buffer)
      ggml_backend_buffer_free(buffer);
    ggml_free(ctx);
  }
  if (bias) {
    auto b = param(name + ".bias");
    for (int i = 0; i < n; i++)
      for (int j = 0; j < a.rows; j++)
        y[i * a.rows + j] += b[j];
  }
  return y;
}
void norm(V &x, string name, bool center = false) {
  int d = weights.at(name + ".weight").rows;
  auto scale = param(name + ".weight"),
       bias = center ? param(name + ".bias") : nullptr;
  require(x.size() % d == 0);
  for (size_t i = 0; i < x.size(); i += d) {
    float mean = 0, sq = 0;
    if (center) {
      for (int j = 0; j < d; j++)
        mean += x[i + j];
      mean /= d;
    }
    for (int j = 0; j < d; j++) {
      float v = x[i + j] - mean;
      sq += v * v;
    }
    float inv = 1.f / sqrtf(sq / d + (center ? 1e-6f : 1e-5f));
    for (int j = 0; j < d; j++)
      x[i + j] = (x[i + j] - mean) * inv * scale[j] + (center ? bias[j] : 0);
  }
}
int patch(int y, int x) {
  return ((y / 2) * (w / 2) + x / 2) * 4 + (y % 2) * 2 + x % 2;
}
V conv(string p, const V &input, bool vision) {
  int d = vision ? 1024 : 2048, n = input.size() / d;
  auto kernel = param(p + (vision ? "spatial_conv" : "conv") + ".weight");
  V z = linear(p + "in_proj", input), out(n * d);
  for (int i = 0; i < n; i++) {
    float *b = &z[i * d * 3];
    for (int j = 0; j < d; j++)
      b[j] *= b[2 * d + j];
  }
  for (int i = 0; i < n; i++) {
    int y = (i / 4) / (w / 2) * 2 + i % 4 / 2,
        x = (i / 4) % (w / 2) * 2 + i % 2;
    int width = vision ? 9 : 7;
    for (int k = 0; k < width; k++) {
      int pos = i - 6 + k;
      if (vision) {
        int r = y + k / 3 - 1, c = x + k % 3 - 1;
        if (r < 0 || r >= h || c < 0 || c >= w)
          continue;
        pos = patch(r, c);
      }
      if (pos < 0)
        continue;
      for (int j = 0; j < d; j++)
        out[i * d + j] += z[pos * 3 * d + j] * kernel[j * width + k];
    }
    for (int j = 0; j < d; j++)
      out[i * d + j] *= z[(i * 3 + 1) * d + j];
  }
  return linear(p + "out_proj", out);
}
void rotateHeads(V &x, int type, int n, int d) {
  int stride = x.size() / n;
  auto &c = rope[type][0], &s = rope[type][1];
  for (int t = 0; t < n; t++)
    for (int a = 0; a < stride; a += d)
      for (int j = 0; j < d / 2; j++) {
        int i = t * stride + a + j, k = t * d + j;
        float u = x[i], v = x[i + d / 2];
        x[i] = u * c[k] - v * s[k];
        x[i + d / 2] = v * c[k + d / 2] + u * s[k + d / 2];
      }
}
V attention(string p, const V &x, int type) {
  bool vis = type == 0;
  int d = vis ? 64 : 128, kv = vis ? 8 : 4, n = x.size() / (16 * d);
  V q = linear(p + "q_proj", x), k = linear(p + "k_proj", x),
    v = linear(p + "v_proj", x);
  norm(q, p + (vis ? "q_layernorm" : "q_norm"));
  norm(k, p + (vis ? "k_layernorm" : "k_norm"));
  rotateHeads(q, type, n, d);
  rotateHeads(k, type, n, d);
  V gates = vis ? V() : linear(p + "gate_proj", x);
  V output(x.size());
  // One score row per worker. Reuse K and V within a group of query heads.
  auto worker = [&](int id) {
    V scores(n);
    for (int a = id; a < 16; a += 4)
      for (int i = 0; i < n; i++) {
        int lo = type == 2 ? max(0, i - 255) : 0, hi = type == 2 ? i + 1 : n;
        int b = a / (16 / kv);
        auto query = &q[(i * 16 + a) * d];
        float peak = -INFINITY;
        for (int j = lo; j < hi; j++) {
          if (type == 1 && i >= state && j >= state && group[i] != group[j]) {
            scores[j] = -INFINITY;
            continue;
          }
          auto key = &k[(j * kv + b) * d];
#ifdef DMA_VK
          float32x4_t a = vdupq_n_f32(0.f), b = vdupq_n_f32(0.f),
                     c = vdupq_n_f32(0.f), e = vdupq_n_f32(0.f);
          for (int z = 0; z < d; z += 16) {
            a = vfmaq_f32(a, vld1q_f32(query + z), vld1q_f32(key + z));
            b = vfmaq_f32(b, vld1q_f32(query + z + 4), vld1q_f32(key + z + 4));
            c = vfmaq_f32(c, vld1q_f32(query + z + 8), vld1q_f32(key + z + 8));
            e = vfmaq_f32(e, vld1q_f32(query + z + 12), vld1q_f32(key + z + 12));
          }
          float dot = vaddvq_f32(vaddq_f32(vaddq_f32(a, b), vaddq_f32(c, e)));
#else
          float dot = 0;
          for (int z = 0; z < d; z++)
            dot += query[z] * key[z];
#endif
          scores[j] = dot / sqrtf(d);
          peak = max(peak, scores[j]);
        }
        float sum = 0;
        auto out = &output[(i * 16 + a) * d];
        for (int j = lo; j < hi; j++) {
#ifdef DMA_VK
          if (scores[j] == -INFINITY) continue;
#endif
          float prob = expf(scores[j] - peak);
          sum += prob;
          auto value = &v[(j * kv + b) * d];
          for (int z = 0; z < d; z++)
            out[z] += prob * value[z];
        }
        float factor =
            1.f / (sum * (vis ? 1.f : 1.f + expf(-gates[i * 16 + a])));
        for (int z = 0; z < d; z++)
          out[z] *= factor;
      }
  };
  thread t1(worker, 1), t2(worker, 2), t3(worker, 3);
  worker(0);
  t1.join();
  t2.join();
  t3.join();
  return linear(p + (vis ? "out_proj" : "o_proj"), output);
}
void layers(V &x, string kinds, bool vision) {
  int d = vision ? 1024 : 2048;
  for (size_t i = 0; i < kinds.size(); i++) {
    string p = (vision ? "vision_tower.layers." : "language_model.layers.") +
               to_string(i) + ".";
    V z = x;
    norm(z, p + "operator_norm");
    z = kinds[i] == 'c' ? conv(p + "conv.", z, vision)
                        : attention(p + "self_attn.", z,
                                    vision            ? 0
                                    : kinds[i] == 'f' ? 1
                                                      : 2);
    if (!vision)
      norm(z, p + "post_operator_norm");
    for (size_t j = 0; j < x.size(); j++)
      x[j] += z[j];
    z = x;
    norm(z, p + "ffn_norm");
    for (size_t off = 0; off < x.size(); off += 256 * d) {
      size_t count = min(size_t(256 * d), x.size() - off);
      V part(z.begin() + off, z.begin() + off + count);
      string f = p + "feed_forward.";
      V a = linear(f + "w1", part), b = linear(f + "w3", part);
      for (size_t j = 0; j < a.size(); j++)
        a[j] *= b[j] / (1 + expf(-a[j]));
      part = linear(f + "w2", a);
      if (!vision)
        norm(part, p + "post_ffn_norm");
      for (size_t j = 0; j < count; j++)
        x[off + j] += part[j];
    }
    report(p);
  }
}
template <class T> void readVec(ifstream &in, vector<T> &v, size_t n) {
  v.resize(n);
  if (!in.read(reinterpret_cast<char *>(v.data()), n * sizeof(T)))
    throw runtime_error("DMA buffer or input failure");
}
int inferFile(const string &dir, const string &inputPath, const string &outputPath,
              bool stream, bool useRepack, bool bench) {
  static mutex gate;
  lock_guard<mutex> lock(gate);
  streaming = stream;
  ggml_cpu_init();
  repack = useRepack;
  int fd = open((dir + "/weights.bin").c_str(), O_RDONLY);
  struct Cleanup {
    int fd;
    ~Cleanup() {
      if (fd >= 0) close(fd);
      if (base && base != MAP_FAILED) munmap(base, bytes);
      base = nullptr;
      weights.clear();
    }
  } cleanup{fd};
  if (fd < 0)
    return 2;
  bytes = lseek(fd, 0, SEEK_END);
  if (bytes != 1081935872)
    return 3;
  base = (char *)mmap(nullptr, bytes, PROT_READ, MAP_PRIVATE, fd, 0);
  if (base == MAP_FAILED)
    return 4;
  ifstream index(dir + "/index");
  string name, vision, text;
  for (int i = 0; i < 424; i++) {
    Weight a;
    if (!(index >> name >> a.offset >> a.rows >> a.cols >> a.packed))
      return 5;
    require(a.offset <= bytes && a.rows > 0 && a.rows <= 128000 && a.cols > 0 &&
            a.cols <= 7680);
    require(a.packed == 0 || (a.packed == 1 && a.cols % 32 == 0));
    const size_t stride = a.packed ? a.cols / 32 * 18 : a.cols * 4;
    require(a.offset % 4 == 0 && size_t(a.rows) <= (bytes - a.offset) / stride);
    require(weights.emplace(name, a).second);
  }
  index >> vision >> text;
  require(vision.size() == 14 && text.size() == 24);
  if (bench) {
    V x(256 * 2048);
    for (size_t i = 0; i < x.size(); i++)
      x[i] = sinf(float(i));
    repack = false;
    string m = "language_model.layers.0.feed_forward.w1";
    auto a = linear(m, x);
    report("baseline");
    repack = true;
    auto b = linear(m, x);
    report("repacked");
    double diff = 0, norm2 = 0;
    for (size_t j = 0; j < a.size(); j++) {
      diff += pow(a[j] - b[j], 2);
      norm2 += a[j] * a[j];
    }
    cout << "relative_l2=" << sqrt(diff / norm2) << endl;
    return sqrt(diff / norm2) < 0.01 ? 0 : 8;
  }
  ifstream input(inputPath, ios::binary);
  vector<int> meta, ids;
  readVec(input, meta, 4);
  int n = meta[0];
  state = meta[1];
  h = meta[2];
  w = meta[3];
  require(n > 0 && n <= 5500 && h > 0 && h <= 100 && w > 0 && w <= 44 &&
          h % 2 == 0 && w % 2 == 0);
  readVec(input, ids, n);
  require(state >= 0 && state <= n &&
          count(ids.begin(), ids.end(), 125030) == h * w / 4);
  for (int id : ids)
    require(id >= 0 && id < 128000);
  readVec(input, group, n);
  V image;
  readVec(input, image, h * w * 1536);
  for (int t = 0; t < 3; t++)
    for (auto &a : rope[t])
      readVec(input, a, t ? 128 * n : 64 * h * w);
  require(input.peek() == EOF);
  report("input");
  image = linear("vision_tower.patchifier", image);
  norm(image, "vision_tower.embedding_norm");
  layers(image, vision, true);
  norm(image, "multi_modal_projector.layer_norm", true);
  image = linear("multi_modal_projector.linear_1", image, true);
  for (float &v : image)
    v *= 0.5f * (1 + erff(v / sqrtf(2)));
  image = linear("multi_modal_projector.linear_2", image, true);
  V x(n * 2048);
  size_t pos = 0;
  for (int i = 0; i < n; i++) {
    require(ids[i] >= 0 && ids[i] < 128000);
    if (ids[i] == 125030) {
      require(pos + 2048 <= image.size());
      copy_n(&image[pos], 2048, &x[i * 2048]);
      pos += 2048;
    } else
      ggml_get_type_traits(GGML_TYPE_Q4_0)
          ->to_float(base + ids[i] * 1152, &x[i * 2048], 2048);
  }
  require(pos == image.size());
  V().swap(image);
  report("projector");
  layers(x, text, false);
  norm(x, "language_model.embedding_norm");
  for (float a : x)
    if (!isfinite(a))
      return 6;
  ofstream output(outputPath, ios::binary);
  output.write((char *)x.data(), x.size() * 4);
  output.close();
#ifdef DMA_VK
  cout << "Vulkan Q4_0 calls=" << gpu().calls << " seconds=" << gpu().seconds << endl;
#endif
  report("finished");
  return output ? 0 : 7;
}

#ifdef DMA_JNI
extern "C" int dma_fixture_infer(const char *dir, const char *input,
                                 const char *output, bool useRepack) {
  try {
    return inferFile(dir, input, output, true, useRepack, false);
  } catch (...) {
    return 9;
  }
}
#else
int main(int argc, char **argv) {
  if (argc != 3) return 1;
  try {
    return inferFile(".", string(argv[1]) + ".input", "last.hidden",
                     string(argv[2]) == "stream", getenv("DMA_REPACK") != nullptr,
                     string(argv[1]) == "bench");
  } catch (const exception &e) {
    cerr << e.what() << endl;
    return 9;
  }
}

#endif
