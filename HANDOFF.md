# PFIT Mobile Dev · Bàn giao

## Phạm vi

Bản phát triển tập trung vào suy luận cục bộ trên Android. Bản tích hợp cũ còn ở [commit a224ebd](https://github.com/n22dccn196/pfit-mobile/tree/a224ebdc88c96a3ca35ec7b97274cd37db983d09). Giữ các nghiên cứu dưới phone_voice/offline để tham khảo. Hướng dẫn cũ về bridge, Tab A9 và Sony chỉ mô tả thí nghiệm trước đây. Không cần chạy chúng để thử bản Dev.

## Luồng thực thi

- [DevActivity](phone_voice/dev/DevActivity.java) nhập weights.bin qua trình chọn tệp Android, từ chối sai kích thước hoặc SHA-256 và thay tệp bằng thao tác nguyên tử. Dữ liệu ứng dụng bị xóa khi gỡ cài đặt. Bản này không yêu cầu Trợ năng, micro, danh sách ứng dụng hoặc quyền quản lý tệp.
- [DmaRuntime](phone_voice/offline/native/DmaRuntime.java) chạy một tác vụ nền. [JNI](phone_voice/offline/native/jni.cpp) gọi [probe.cpp](phone_voice/offline/native/probe.cpp) qua libdma2b.so. Mô hình dùng mmap và ggml. [DmaDecoder](phone_voice/offline/live/DmaDecoder.java) chấm điểm hai nhóm ứng viên từ trạng thái ẩn. Chỉ số mục tiêu bắt đầu từ 1.
- [Mẫu](phone_voice/offline/live/sample.py) tạo ảnh 320 × 736 cho bốn biểu tượng. [fixture.py](phone_voice/offline/native/fixture.py) tạo 894 token, 46 × 20 hàng ảnh, 1.536 số thực mỗi hàng. APK đóng gói index, input và head. Trọng số đầy đủ nạp sau khi cài.
- API LLM chỉ được gọi khi người dùng bấm gửi. Mã không theo chuyển hướng HTTP, không tự đính kèm màn hình hoặc kết quả DMA. Không có khóa dùng chung.

## Trọng số

Nguồn [DMA-2B](https://huggingface.co/tuanhqv123/DMA-2B/tree/7f86675c93237388ca070d0d2b73cc78e3f5d12b) dựa trên Liquid AI d1-2B. Đọc [giấy phép](model/LICENSE), đặc biệt mục 4 và 5. Giữ nguyên thông báo khi chuyển giao. Bản gốc 3.836.417.920 byte được chia sau khi nén zstd. Các tệp tải qua dev/fetch.sh đều được kiểm SHA-256 trước khi dùng.

- weights.bin 1.081.935.872 byte là bản Q4_0 đầy đủ kèm các tensor nhỏ FP32. Bản .tar.zst chứa cùng trọng số, index và thông báo. Hai bản CPU trong kho thí nghiệm trùng từng byte.
- FFN4, FFN8, FFN16 và ba tệp .pte dùng đo một lớp. Không phải checkpoint chạy toàn mạng. Chưa có checkpoint đầy đủ 8 bit hoặc 16 bit khác ngoài bản gốc trong nguồn bàn giao.
- Khi tự chuyển đổi, cần thêm uv, Internet lần đầu và dung lượng cho PyTorch, nguồn và kết quả. dev/prepare.sh kiểm 40 tệp theo [danh sách băm](phone_voice/offline/et/source.sha256). Công cụ Python chạy mã mô hình đã ghim. Để tránh tải lại checkpoint, chạy dev/fetch.sh original trước. Không ghi đè tệp người dùng trong private/ hoặc đưa ảnh thật lên Git.

## Nghiệm thu và công việc tiếp theo

Trên Linux, bản Q4 đi qua 24 lớp ngôn ngữ và trả về click, mục 2 với mẫu đóng gói. Đã build APK ARM64 và xác minh chữ ký. Đây là một phép thử chức năng. Chưa xác nhận thời gian và bộ nhớ trên điện thoại cho bản Dev, chưa gọi LLM bằng khóa thật. Nghiệm thu Sony đang tạm dừng.

1. Khi có thiết bị được phép thử, làm theo README, thử tệp sai, khởi động lại app, chạy mẫu hai lần khi ngắt mạng. Ghi model máy, phiên bản Android, thời gian, bộ nhớ và kết quả.
2. Để phát triển đầu vào động, đối chiếu mã thử DmaImage, DmaBpe và DmaInput với mẫu Python. DmaInput cũ còn phụ thuộc đường dẫn fixture, cần xử lý 920 hàng ảnh thành 230 token. Các lớp này chưa được dùng trong bản Dev.
3. Nếu tích hợp thao tác Android, xác minh màn hình và mục tiêu trước khi thực hiện. Kiểm tra kết quả thực tế và loại bỏ phản hồi muộn khi người dùng tiếp quản.

## Kiểm tra tái lập

Đã ghép model.safetensors từ sáu phần và so khớp SHA-256. Trong môi trường Python 3.12 mới, dev/prepare.sh pack tái tạo đúng weights.bin và index. dev/prepare.sh sample tái tạo đúng compact-guided.input và compact-guided.head theo dev/sample.sha256. Kiểm tra trên CPU Linux dùng dữ liệu tổng hợp và bộ giải mã Java, mất khoảng 28 giây trong một lượt. Không suy rộng sang hiệu năng điện thoại.
