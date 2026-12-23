# PFIT Mobile Dev

Bản phát triển Android chạy **DMA-2B Q4_0 trên CPU của điện thoại**. Không cần máy chủ DMA, tài khoản hay API key để chạy mẫu. LLM là phần tùy chọn độc lập.

## Thử trên điện thoại

1. Dùng Android 14 trở lên, ARM64 hỗ trợ FP16 và dot product. Dành ít nhất 2,5 GB trống cho bản tải về và bản sao trong ứng dụng. Xem [giấy phép mô hình](model/LICENSE), [nguồn](model/NOTICE.md) và [thay đổi](model/CHANGES.md).
2. Tải [PFIT-Mobile-Dev.apk](https://github.com/n22dccn196/pfit-mobile/releases/download/dma-v1/PFIT-Mobile-Dev.apk) và [weights.bin](https://github.com/n22dccn196/pfit-mobile/releases/download/dma-v1/weights.bin) về điện thoại. Đối chiếu [SHA-256](model/SHA256SUMS) trước khi cài APK. Gói `vn.e07.voice.dev` cài riêng, không thay ứng dụng đang dùng.
3. Mở PFIT Mobile Dev, nhấn **Chọn weights.bin** rồi chọn tệp vừa tải. Ứng dụng kiểm tra kích thước và SHA-256 trước khi lưu vào thư mục riêng. Có thể xóa bản trong Downloads sau khi nạp thành công.
4. Tắt Wi-Fi và dữ liệu di động rồi bấm **Chạy DMA trên CPU**. Mẫu mô phỏng yêu cầu “Mở Chrome” trên màn hình có bốn biểu tượng. Kết quả tham chiếu là `click → 2`. Ứng dụng hiển thị dự đoán và thời gian. Mẫu chưa điều khiển ứng dụng thật.

## LLM tùy chọn

Nhập URL HTTPS đầy đủ của API tương thích Chat Completions, tên model, API key của bạn và câu hỏi. Bấm **Gửi câu hỏi tới LLM**. Chỉ dùng endpoint bạn tin cậy. Khóa ở bộ nhớ của màn hình hiện tại, không được ghi vào Git, APK hay tệp cấu hình. Câu hỏi gửi tới dịch vụ có thể phát sinh phí. Kết quả LLM hiện hiển thị riêng, chưa nối thành vòng lặp lập kế hoạch cho DMA.

## Phát triển

```bash
git clone https://github.com/n22dccn196/pfit-mobile.git
cd pfit-mobile/phone_voice
bash build.sh
```

Dùng Linux x86_64, Git, curl, tar, zstd, JDK 21, Android SDK 34, Android NDK r27c, CMake và Ninja. Đưa aapt, zipalign, apksigner và d8 vào PATH. Đặt ANDROID_NDK_HOME tới thư mục NDK. ANDROID_JAR mặc định là `$HOME/Android/Sdk/platforms/android-34/android.jar`. Bản build tải mẫu đã băm và llama.cpp b6000. APK tạo tại `out/PFIT-Mobile-Dev.apk`. Khóa thử tự sinh trong private/, không dùng để phát hành sản phẩm.

| Từ thư mục phone_voice | Mục đích |
|---|---|
| `bash dev/fetch.sh phone` | Tải APK và weights.bin vào out/download |
| `bash dev/fetch.sh q4` | Giải nén trọng số và index đã kiểm tra vào out/native |
| `bash dev/check-host.sh` | Sau khi build và tải Q4, chạy cùng lõi C++ và decoder Java trên Linux có g++ |
| `bash dev/fetch.sh original` | Ghép sáu phần và xác minh model.safetensors |
| `bash dev/fetch.sh ffn` | Lấy các phép thử một lớp FFN, không nạp vào app |
| `bash dev/prepare.sh pack` | Dùng uv và Python để chuyển checkpoint gốc sang Q4_0 |
| `bash dev/prepare.sh sample` | Tái tạo bộ tensor từ màn hình tổng hợp |

Xem [bàn giao](HANDOFF.md) và [tất cả tệp phát hành](https://github.com/n22dccn196/pfit-mobile/releases/tag/dma-v1). Không cần cài Python hoặc chạy dịch vụ trên máy tính để dùng APK đã build.
