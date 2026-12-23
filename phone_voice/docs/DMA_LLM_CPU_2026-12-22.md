# DMA và LLM chạy trên CPU · 22/12/2026

Đề xuất thử [Qwen3-4B](https://huggingface.co/Qwen/Qwen3-4B) khi DMA cung cấp trạng thái giao diện dưới dạng văn bản. Nếu LLM cần đọc trực tiếp ảnh màn hình, hãy đánh giá riêng [Qwen3-VL-4B-Instruct](https://huggingface.co/Qwen/Qwen3-VL-4B-Instruct), bản hỗ trợ cả ảnh và văn bản.

[Kho GGUF chính thức của Qwen](https://huggingface.co/Qwen/Qwen3-4B-GGUF/tree/main) ghi dung lượng tệp Q4_K_M là **2,5 GB**. Chưa đo RAM và độ trễ khi chạy DMA.

Lệnh thử với tệp đã tải về thư mục hiện tại

```bash
llama-server -m ./Qwen3-4B-Q4_K_M.gguf --device none -ngl 0
```

Theo [tài liệu llama-server](https://github.com/ggml-org/llama.cpp/blob/master/tools/server/README.md), `--device none` tắt chuyển tải tính toán sang thiết bị tăng tốc và `-ngl 0` đặt số lớp lưu trong VRAM bằng 0. Chưa chạy thử lệnh trên máy đích.

## Đối chiếu Ubuntu lúc 17:19 ngày 22/12/2026, UTC+7

Các số dưới đây là ảnh chụp trạng thái lúc DMA đang chờ. Chưa đo đỉnh tải đồng thời.

| Nguồn đo trực tiếp trên Ubuntu | Kết quả |
|---|---|
| GET /health cổng 8700 | DMA-2B, CUDA BF16, ảnh rộng 720, 453 yêu cầu, 0 lỗi, 4,02 GB theo ứng dụng |
| nvidia-smi | RTX 3060 Ti 8192 MiB, tiến trình DMA 5462 MiB, còn trống 2356 MiB, GPU 0% |
| lscpu, free -h, vmstat 1 3 | i5-13600K, 20 luồng, RAM 31 GiB với 19 GiB khả dụng, CPU rảnh 83–84% trong hai mẫu một giây |
| df -h | / và /tmp còn 198 MiB, /srv/mobile-agent còn 22 GiB |

Dùng số VRAM trống do trình điều khiển báo để lập ngân sách. Không lấy tổng VRAM trừ con số 4,02 GB do dịch vụ công bố. Đặt model, bộ nhớ đệm, thư mục build, TMPDIR và log trên phân vùng /srv/mobile-agent. Kiểm tra dung lượng gốc trước khi cài thêm gói. Chưa thay đổi máy chủ.

## Lựa chọn khi cần ảnh màn hình

[Phone.get_screen_data](../pro_phone.py#L73) truyền ảnh và danh sách phần tử trống. [Cấu hình Pro](../pro_runtime.py#L21) chọn Qwen4-35B-A3B-FP8. [Địa chỉ máy chủ](../pro.sh#L10) và [kiểm tra kết nối](../pro_phone.py#L126) cố định cổng 18191. Chạy hai dịch vụ cạnh nhau chưa tạo luồng phối hợp DMA và Pro. Thử nghiệm dưới đây dùng cổng riêng, giữ nguyên Ticket 12.

| Tệp chính Q4_K_M và bộ chiếu ảnh Q8_0 | Tổng dung lượng tệp | Nhận định |
|---|---:|---|
| [Qwen3-VL-4B-Instruct](https://huggingface.co/api/models/Qwen/Qwen3-VL-4B-Instruct-GGUF/tree/main) | 2.951.255.968 byte, khoảng 2815 MiB | Ưu tiên thử trên CPU |
| [Qwen3-VL-2B-Instruct](https://huggingface.co/api/models/Qwen/Qwen3-VL-2B-Instruct-GGUF/tree/main) | 1.552.463.168 byte, khoảng 1481 MiB | Đối chứng nếu bản 4B quá chậm |

Dung lượng tệp chưa gồm bộ nhớ ngữ cảnh, xử lý ảnh và vùng làm việc. Bản 2B chỉ còn khoảng 875 MiB chênh lệch với VRAM trống lúc DMA nhàn rỗi. Chưa đủ bằng chứng để phân bổ tiếp GPU.

Ví dụ cấu hình thử sau khi chuẩn bị tệp. Các cờ theo [llama-server](https://github.com/ggml-org/llama.cpp/blob/master/tools/server/README.md). Tham số 6 luồng, ngữ cảnh 4096 và một yêu cầu cùng lúc là điểm xuất phát cho bài thử ngắn.

```bash
llama-server --host 127.0.0.1 --port 18192 --device none -ngl 0 \
  --no-mmproj-offload -t 6 -c 4096 -np 1 \
  -m ./Qwen3VL-4B-Instruct-Q4_K_M.gguf \
  --mmproj ./mmproj-Qwen3VL-4B-Instruct-Q8_0.gguf
```

## Đo trước khi tích hợp

1. Dùng cùng tập ảnh thử không chứa dữ liệu cá nhân. Đo DMA riêng, model đọc ảnh riêng, rồi cả hai cùng nhận yêu cầu. Làm nóng và ghi riêng ít nhất 30 lượt mỗi cấu hình. Giữ nguyên kích thước ảnh, số token trả lời và độ dài ngữ cảnh.
2. Ghi p50/p95 độ trễ DMA, thời gian tới token đầu tiên, token/giây, đỉnh VRAM, RAM, swap, lỗi và độ chính xác chọn mục tiêu. Kiểm tra gọi công cụ và độ dài prompt Pro thực tế riêng.
3. Ngưỡng đề xuất cho thử nghiệm ban đầu là không có lỗi thiếu bộ nhớ, DMA không khởi động lại và p95 DMA tăng tối đa 10%. Nếu vượt, dừng riêng LLM và giảm số luồng. Không tự động đổi model của bản đang chạy.

## Hai mô hình trên cùng GPU sau khi nén DMA

Đọc header model.safetensors của [DMA-2B](https://huggingface.co/tuanhqv123/DMA-2B) revision `7f86675c93237388ca070d0d2b73cc78e3f5d12b` đang chạy. Checkpoint có 1.918.181.888 phần tử BF16, tương đương 3.659 MiB trọng số. Dùng số liệu tiến trình 5.462 MiB để tính phần bộ nhớ còn lại. Giữ embedding, nhánh hình ảnh và projector ở BF16.

| Phạm vi trong language_model.layers | INT8, VRAM trống dự kiến | NF4, VRAM trống dự kiến |
|---|---:|---:|
| Chỉ feed_forward.w1/w2/w3 | 3436 MiB | 3976 MiB |
| Thêm self_attn và conv.in_proj/out_proj | 3754 MiB | 4454 MiB |

Tính trên các ma trận hai chiều. Cộng vào 2356 MiB trống ban đầu 1 byte mỗi phần tử chuyển sang INT8 hoặc 1,5 byte nếu chuyển sang 4 bit. Đây là kịch bản lạc quan, giả định các phần khác giữ nguyên, chưa trừ metadata, vùng nhớ tạm hoặc đỉnh suy luận. NF4 là dạng 4 bit khác INT4. Xem [Linear4bit](https://huggingface.co/docs/bitsandbytes/en/reference/nn/linear4bit) và [yêu cầu phần cứng](https://huggingface.co/docs/bitsandbytes/en/installation). GPU báo compute capability 8.6. Môi trường DMA có torch 2.14.0+cu130, transformers 5.22.2, chưa thấy bitsandbytes hoặc torchao. Chưa xác minh tương thích thư viện.

Ưu tiên đo INT8 trên ba ma trận feed_forward trước cùng Qwen3-VL-2B Q4_K_M. Sau khi trừ 1481 MiB tệp model và projector còn khoảng 1955 MiB cho các phần phát sinh. Nếu cần giảm thêm bộ nhớ, thử NF4 trên cùng tập lớp trước khi mở rộng. Đo trên môi trường tách biệt, so với BF16 cùng ảnh, cùng đầu vào, ghi độ chính xác hành động và vị trí chạm. Không nạp thêm một bản DMA đầy đủ bên cạnh dịch vụ hiện tại. Nếu dùng chính GPU này, bố trí cửa sổ bảo trì và đường khôi phục BF16 trước khi đổi tiến trình.
