# Chọn chỉ dẫn khi mất mạng

Thử phân loại độc lập, không gửi lệnh cho Agent. A mở Đồng hồ, B xem danh sách báo thức, C nhân hai số, D dừng để hỏi lại. D bao gồm cả yêu cầu ngoài phạm vi. Không suy ra ý định mới từ Take Over. Chưa đánh giá khả năng sinh kế hoạch hoặc trích đủ tham số.

Cả hai mô hình GGUF chạy lần lượt trên SM-X110 bằng llama.cpp b6000 tĩnh arm64, ba luồng, qua ADB. Không gọi dịch vụ suy luận. Bước ghép điểm và áp dụng quy tắc chạy bằng Python trên máy tính. Không đánh giá chế độ máy bay hay tích hợp Android APK.

| Phương án | Đúng ban đầu | Sau sửa quy tắc trên cùng dữ liệu | Chọn nhầm tác vụ trong 6 câu cần dừng |
|---|---:|---:|---:|
| Qwen2.5-0.5B-Instruct Q4_K_M, lấy logit lớn nhất trong A/B/C/D | 7/18 | 7/18 | 6 |
| Qwen3-Embedding-0.6B Q4_K_M, cosine với ba mô tả và quy tắc | 15/18 | 17/18 | 0 |
| Chỉ nhận khi cả hai đồng ý, còn lại D | 13/18 | 13/18 | 0 |

Thời gian trung vị tính từ xử lý chuỗi đến lấy điểm trên máy, không tính nạp mô hình, truyền dữ liệu và ba mô tả mẫu, là 365,3 ms với embedding và 1.892,3 ms với LLM. Chưa đo thời gian đổi mô hình khi dùng kết hợp.

[Bảng đầu](first.txt) và [phát lại](replay.txt) khác nhau ở hai câu. Chuẩn hóa cụm ứng dụng trước khi xét từ phủ định đã tránh nhầm dụng với đừng sau bỏ dấu. Câu mo bao thuc còn bị từ chối. Tập nhỏ tự soạn và quy tắc có dùng từ vựng của tập này. Cần kiểm tra độc lập trước khi dùng để thực thi. Bộ chọn có thể bỏ lọt yêu cầu nhiều ý. Không tự học từ thao tác sau tiếp quản.

## Tái lập

Từ phone_voice trên Ubuntu 24.04 amd64 có APT index, sau khi tạo môi trường ở [et](../et/README.md). Đặt EMBEDDING trỏ đến tệp qwen3-embedding-0.6b-q4_k_m.gguf đã có, chọn thiết bị bằng ANDROID_SERIAL. run.sh kiểm SHA-256 hai mô hình. Mỗi lần đẩy một mô hình và xóa sau khi dùng. Chạy trong thư mục out/route riêng của phép thử.

```bash
set -e
bash offline/route/build.sh
curl -fsSL https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf -o out/route/instruct.gguf
bash offline/route/run.sh
out/et/env/bin/python -m unittest discover -s offline/route
out/et/env/bin/python offline/route/evaluate.py
```
