# Thử nghiệm offline trên Samsung Tab A9

Mục tiêu là thực hiện tác vụ cục bộ khi không có mạng. Không gọi máy chủ khi chạy phép thử trên Android. ADB chỉ chuyển tệp, khởi chạy và lấy kết quả. Chưa tích hợp vào APK, chưa kiểm thử ở chế độ máy bay.

## Phạm vi và số đo

SM-X110, Android 16, arm64, RAM tổng 3855988 KiB, khả dụng 1101348–1217588 KiB trong các lần đọc. DMA-2B revision 7f86675c93237388ca070d0d2b73cc78e3f5d12b có 1918181888 phần tử BF16. Chạy một vector cố định dài 2048 qua khối feed-forward đầu tiên trong 24 khối ngôn ngữ. Ba ma trận thật, phép nhân vô hướng Java, tích lũy FP32. INT8 và INT4 đối xứng theo nhóm 64, mỗi nhóm có một hệ số FP32. Đây không phải NF4 trên Ubuntu.

| Dạng | MiB toàn bộ trọng số nếu áp dụng đồng nhất | Lượt 1 (ms) | Lượt 2 (ms) | Cosine với BF16 |
|---|---:|---:|---:|---:|
| BF16 | 3658,6 | 394,1 | 392,0 | 1 |
| INT8 | 1943,7 | 344,2 | 335,9 | 0,999964 |
| INT4 | 1029,0 | 192,6 | 192,9 | 0,987661 |

Ước lượng không gồm bộ nhớ trung gian và runtime. Chưa đo số trang thực sự cần giữ trong RAM hoặc hiệu năng kernel ARM tối ưu. Cosine đối chiếu Python cùng định dạng vượt 0,99999. Không suy ra độ chính xác hành động hay thời gian suy luận toàn mô hình. Còn thiếu encoder ảnh, phần còn lại của mạng ngôn ngữ, bộ tạo đầu vào và đầu ra quyết định trên Android.

## Chỉ dẫn

GuideTest kiểm tra 22 điều kiện bằng câu mẫu, cờ trạng thái mô phỏng và kết quả phép tính. Bộ chọn chỉ nhận ba nhóm lệnh. Không tự thực hiện yêu cầu mơ hồ. Take Over kết thúc quyền ghi nhận thành công của lượt cũ. Khi người dùng quay lại, xác nhận mục tiêu, đọc lại màn hình và mở lượt mới. Không dùng lịch sử chạm sau khi tiếp quản làm dữ liệu đúng mặc định.

Đề xuất lưu mẫu đã được kiểm tra từ hai nguồn, lượt hoàn thành có bằng chứng và mẫu tạo trước bằng LLM trên máy chủ. Mỗi mẫu cần tham số, ứng dụng đích, điều kiện bắt đầu, chỉ dẫn từng bước và dấu hiệu hoàn thành. Nạp từng bước theo trạng thái, dừng nếu không có tiến triển. Chưa triển khai kho lưu, đồng bộ hoặc tự học.

## Chạy lại

Từ phone_voice, chạy trên máy có checkpoint và PyTorch cùng safetensors. Sao chép ba tệp kết quả vào out/offline của máy có Android SDK. Không commit trọng số.

```sh
python3 offline/export_probe.py /path/to/model.safetensors out/offline
ANDROID_SERIAL=<serial> bash offline/run.sh
```
