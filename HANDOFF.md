# Bàn giao kỹ thuật ngày 23/12/2026

## Phạm vi và quyết định

Nguồn phone_voice từ ai-backend tại 8f14885587c4dc261e55666da6c5a8820c90d520. Đây là bản tách riêng, đã thay số sê-ri bằng biến mẫu, thêm hai báo cáo trong docs, qnn_probe.cpp và phần mobile_use mà dma.sh cần. Script dma.sh dùng nguồn trong repo và PFIT_RUNTIME_DIR. Không chuyển lịch sử dự án mẹ.

Đích là một ứng dụng, một dịch vụ Agent. Chạm để nói tiếng Việt qua ZipFormer, tự kết thúc câu. Khi có mạng, LLM trên RTX 3060 Ti lập kế hoạch. DMA-2B trên điện thoại quyết định thao tác qua Android native và Trợ năng. Kho chỉ dẫn hỗ trợ khi mất kết nối LLM. Không huấn luyện thêm. Tách mục tiêu này khỏi chế độ DMA qua server hiện có. Giữ Stop và Take Over. Sau khi người dùng tiếp quản, không coi thao tác của họ là xác nhận hoàn thành.

## Trạng thái kiểm chứng

- check.sh trả mã 0 trên Linux với checkout runtime sạch tại revision trong README và .venv có sẵn. Python chạy 38 bài, bỏ qua một bài cần PHONE_MODE=dma. Bộ DMA chạy riêng 13 bài đạt, bộ Plan 20 bài đạt. Các kiểm tra Java, Pro và replay trong script hoàn tất. Đã build và kiểm chữ ký APK thử nghiệm PFIT Mobile 0.3.36 (39) với JDK 21, NDK r27c, bộ phụ thuộc tải sẵn và địa chỉ loopback. Chưa tạo lại môi trường Python từ đầu hoặc cài bản này lên thiết bị.
- Xem phone_voice/offline/p0/CPU/sony-xq-dq44.txt và GPU/sony-vk.txt. Sony XQ-DQ44 chạy một mẫu compact-guided CPU khoảng 73,64 giây, Vulkan khoảng 73,08 giây. Một mẫu chưa chứng minh GPU nhanh hơn. Lần mở Chrome từ Home trước đây còn dùng máy tính chuẩn bị đầu vào, giải mã và chạm qua ADB. Chưa nghiệm thu tự chạy offline. NPU chưa có bằng chứng chạy suy luận.
- Tạm dừng thử trên Sony cho đến khi chủ dự án mở lại. Không tự cài APK, đổi quyền hoặc khởi động lại máy.

## Tiếp tục theo thứ tự

1. Từ gốc repo chạy `git switch -c work/offline`, `git apply --check integration.patch`, rồi `git apply integration.patch` để lấy phần dở của PhoneService.java và offline/live/DmaInput.java. Patch chưa biên dịch. Bổ sung DmaBpe và DmaInput vào danh sách javac của build.sh khi tích hợp. Kiểm thử 46 × 20 = 920 hàng đặc trưng, mỗi hàng 1536 float, gộp thành 230 token ảnh. Đối chiếu BPE, prompt, RoPE và ánh xạ nhãn với Python trên dữ liệu giả.
2. Xem phone_voice/offline/et/README.md và offline/native/README.md để chuẩn bị DMA-2B và trọng số Q4_0. export_assets.py cần out/dma/tokenizer.json, out/live/compact-guided.input và compact-guided.head. Tạo lại bằng mẫu công khai hoặc giả lập, kiểm tra kích thước trước khi dùng. Không đóng gói dữ liệu màn hình thật. Xác minh sao chép out/assets/dma vào thư mục chạy, bao gồm candidate-head.bin. Build APK thông thường chưa đủ để có mô hình offline.
3. Kiểm tra launcher Sony, chỉ số đích bắt đầu từ 1, đúng ứng dụng tiền cảnh và kết quả ghi. Hủy kết quả đến muộn khi màn hình đổi, Stop hoặc Take Over. Chạy lại check.sh và build từ thư mục sạch.
4. Tách thử nghiệm HTP tại offline/htp. Thử toán tử lượng tử hóa với CPU fallback tắt, lưu bằng chứng backend thực thi và so với CPU cùng fixture. File qnn_probe.cpp là bản thử.
5. Khi được phép, bắt đầu từ Home, bật máy bay và xác minh Wi-Fi đã tắt. Nói “Mở Chrome”, kiểm tra đúng ứng dụng mà không nhờ PC hoặc server. Sau đó quay tiếng Việt từng tác vụ có kết quả xác minh được, ví dụ đặt báo thức 06 giờ 35 ngày mai và tạo lịch họp 14 giờ đến 14 giờ 45 thứ Hai tới. Để chỉ đường trực tuyến ở nhóm có mạng.

## Bàn giao vận hành

Người nhận cần quyền đọc repo, SDK, nguồn mô hình hợp lệ và thông tin endpoint do quản trị viên cấp riêng. Xem phone_voice/dma_trial/README.md trước khi cấu hình private/dma.env. Không lưu token, khóa ký, bản ghi giọng nói, ảnh màn hình hay tệp mô hình trong Git. Bản bàn giao không chứa các tệp này. Đổi khóa ký phải có kế hoạch bảo toàn dữ liệu. Chỉ thử trên thiết bị và tài khoản thử nghiệm vì chế độ liên tục có thể thực thi nhiều thao tác.

## Kỹ năng gợi ý

Nếu dùng Codex, gọi $diagnosing-bugs để tái hiện sai lệch tensor và $handoff để cập nhật kết quả khi đổi người phụ trách.
