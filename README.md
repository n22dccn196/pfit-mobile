# E07 Voice · PFIT Mobile

PFIT Mobile là trợ lý giọng nói tiếng Việt dùng ZipFormer và DMA để thao tác trên Android. Bản thử nghiệm gồm ứng dụng Android ARM64 `vn.e07.voice` và cầu nối Python. **Tạm dừng nghiệm thu Sony.** Đọc [bàn giao](HANDOFF.md) trước khi chạy trên thiết bị. Các README con ghi lại từng giai đoạn, có thể mô tả phiên bản cũ.

## Tải mã nguồn

```bash
git clone https://github.com/n22dccn196/pfit-mobile.git
cd pfit-mobile
```

## Kiểm tra trên Linux

Phần Python dùng [runtime bên ngoài của Google](https://api.github.com/repositories/1333399642) theo giấy phép Apache-2.0. PFIT đọc tên gói từ pyproject.toml của phiên bản đã ghim.

Cần Git, Bash, curl, Python 3.12+, JDK 21 và uv. Chạy từ gốc repo, chọn thư mục runtime chưa tồn tại hoặc dùng bản đã có đúng revision.

```bash
export PFIT_RUNTIME_DIR="$PWD/../pfit-runtime"
runtime_url=$(curl -fsSL https://api.github.com/repositories/1333399642 | python3 -c 'import json,sys; print(json.load(sys.stdin)["clone_url"])')
git clone "$runtime_url" "$PFIT_RUNTIME_DIR"
git -C "$PFIT_RUNTIME_DIR" checkout --detach 351ca8422f7b5b54e80a9c1ce03a222e02415b6b
(cd "$PFIT_RUNTIME_DIR" && uv sync --frozen)
bash phone_voice/check.sh
```

Kiểm tra nhanh không cần runtime bằng `(cd phone_voice && python3 -m unittest discover -v)`. Bài kiểm tra DMA cần môi trường riêng do dma.sh tạo. Không thêm đối số live, decoder hoặc device khi chỉ kiểm thử trên máy tính.

## Tạo APK thử nghiệm

1. Cài Android SDK platform 34, NDK r27c cho Linux x86_64, CMake, Ninja, curl, unzip, tar, bzip2 và OpenSSL. Đưa aapt, zipalign và apksigner vào PATH. Đặt ANDROID_NDK_HOME và ANDROID_JAR nếu dùng đường dẫn khác mặc định trong build.sh và offline/native/android.sh.
2. Trong phone_voice, tải ggml từ bản llama.cpp b6000 và build với địa chỉ IPv4 riêng của máy chạy bridge.

```bash
cd phone_voice
mkdir -p out/route
git clone --depth 1 --branch b6000 https://github.com/ggml-org/llama.cpp.git out/route/llama.cpp-b6000
VOICE_IP="${BRIDGE_IPV4:?Đặt BRIDGE_IPV4 trước}" bash build.sh
```

dependencies.sh kiểm SHA-256 của ZipFormer tiếng Việt, Silero VAD, sherpa-onnx, Kotlin và R8. APK ở out/E07.apk chứa token của bridge. Giữ kín APK, private/ và out/. Khóa demo tự sinh có mật khẩu mặc định, chỉ dùng thử nội bộ. Khóa mới không cập nhật đè được bản cài ký bằng khóa khác. Không gỡ ứng dụng đang có dữ liệu.

## Tài liệu

- [Cầu nối, quyền và cách chạy](phone_voice/README.md) · [kịch bản tiếng Việt](phone_voice/DEMO_VI.md)
- [Thí nghiệm offline](phone_voice/offline/README.md) · [JNI](phone_voice/offline/native/INTEGRATION.md) · [QNN](phone_voice/offline/htp/README.md)
- [Mã nguồn mobile_use được trích theo MIT](mobile_use/LICENSE). Kiểm tra quyền phân phối riêng của mô hình, SDK và mã nội bộ trước khi chia sẻ rộng hơn.
