# FFN DMA-2B trên Tab A9 SM-X110

Đo riêng FFN lớp đầu với [dữ liệu thử BF16](../README.md). TorchAO dùng trọng số INT4 theo nhóm 32 và kích hoạt INT8 động. Mỗi hình dạng tạo một PTE 26.546.176 byte. Cả ba phép chiếu tuyến tính, SiLU và phép nhân nằm trong một đồ thị XnnpackBackend, không còn toán tử ngoài delegate. Module.load dùng mmap và yêu cầu một luồng.

| Vector | Nạp ms | Lần đầu ms | p50 ms | p95 ms | Cosine TorchAO | Cosine BF16 |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 9,070 | 117,850 | 2,410 | 2,755 | 0,99995746 | 0,99087371 |
| 32 | 8,529 | 158,944 | 42,363 | 42,951 | 0,99993539 | 0,98625602 |

[Số đo gốc](sm-x110.txt) gồm đủ 30 lượt ấm. Sai số L2 tương đối lớn nhất so với TorchAO là 0,923% và 1,137%, dưới ngưỡng thử nghiệm 5%.

Mỗi dòng dùng một tiến trình mới, cache hệ điều hành có thể còn nóng. Đo forward và sao chép đầu ra Java cho cả nhóm. Sau lần đầu đo 30 lượt, p95 lấy mẫu thứ 29 đã sắp xếp. Cosine nhỏ nhất trên từng vector qua 31 lượt phải vượt 0,999 với TorchAO và 0,95 với trọng số BF16 tính bằng FP32. Nhóm 32 thêm 31 vector ngẫu nhiên seed 43.

| Vector | RSS ban đầu KiB | RSS sau nạp | RSS sau lần đầu | RSS cuối | VmHWM KiB |
|---:|---:|---:|---:|---:|---:|
| 1 | 110500 | 113560 | 141056 | 142268 | 166628 |
| 32 | 112324 | 115408 | 145688 | 150748 | 169124 |

Số đo gồm cả runtime trong tiến trình app_process. Chưa đo toàn mạng, độ đúng hành động, APK hoặc chế độ máy bay. Suy luận cục bộ, ADB dùng để chuyển tệp và chạy thử.

## Chạy từ phone_voice

Dùng đúng out/offline/ffn16.bin của phép thử trước (SHA-256 của đầu vào và trọng số, kiểm tra riêng sai số tham chiếu), Java 21, SDK 34 và thiết bị arm64 đã chọn bằng ANDROID_SERIAL.

```bash
set -e
bash offline/et/setup.sh
uv venv out/et/env --python 3.12
py=out/et/env/bin/python
uv pip install --python "$py" torch==2.12.1 --index-url https://download.pytorch.org/whl/cpu
uv pip install --python "$py" executorch==1.5.1 torchao==0.18.0 safetensors
export OMP_NUM_THREADS=3
if [[ ! -f out/offline/ffn16.bin ]]; then
    "$py" offline/export_probe.py "${DMA_CHECKPOINT:?Set DMA_CHECKPOINT to model.safetensors}" out/offline
fi
"$py" -m unittest discover -s offline/et
"$py" offline/et/export_ffn.py
bash offline/et/run.sh
```

## Thử từng toán tử và đối chứng một màn hình

Từ phone_voice, sau phần thiết lập trên, dùng Python 3.12 trong out/et/env. Tải bản 7f86675 vào thư mục riêng, kiểm 40 SHA-256 gồm cả mã Python của bản phát hành trước khi chạy mã mô hình cục bộ. Để tránh trộn tệp, dùng thư mục out/dma mới cho lần tái lập.

```bash
set -e
py=out/et/env/bin/python
bash offline/et/fetch_dma.sh
export OMP_NUM_THREADS=3
"$py" offline/et/operators_dma.py
"$py" offline/et/operators_dma.py out/dma/model.safetensors
bash offline/et/run.sh operators
uv pip install --python "$py" transformers==5.19.0 pillow safetensors
uv pip install --python "$py" torchvision==0.27.1 --index-url https://download.pytorch.org/whl/cpu --no-deps
HF_HUB_OFFLINE=1 OMP_NUM_THREADS=8 "$py" offline/et/reference_dma.py
```

[Đo trực tiếp trên Tab A9](sm-x110-operators.txt) với tensor FP32 tổng hợp, hai lượt mỗi đồ thị, so từng số với Python bằng ngưỡng 1e-5 + 1e-4 × trị tuyệt đối tham chiếu. Hai convolution depthwise lấy trọng số thật lớp đầu, chưa gồm phép chiếu và cổng. Ba attention dùng Q/K/V sau vị trí giả lập, so với SDPA. Full dùng mặt nạ set với hai câu hỏi 4 token. Sliding dùng cửa sổ 256 trên 260 vị trí. Vision dùng 64 vị trí. Pointer thử softmax của tích vô hướng đã che vị trí. Các phần ngoài XNNPACK được liệt kê trong log.

[Đối chứng CPU](cpu-reference.json) dùng ảnh mẫu AndroidControl tập 27 bước 1 của bản phát hành, FP32 từ BF16, tắt calibration như example.py. Cùng thứ tự 48 phần tử và cùng lựa chọn click phần tử 13. Có chỉ dẫn gốc thì xác suất mục tiêu đạt 0,98769 so với 0,69272 khi chỉ có mục tiêu. Đây là một cặp mẫu dùng chỉ dẫn do tác giả cung cấp. Chưa đo độ chính xác tổng thể hoặc quyết định hỏi lại.

Với 5.439 token, một ma trận điểm FP32 đặc cho 16 đầu cần 1.805,6 MiB. Riêng 64 truy vấn trên 4 đầu với đủ 5.439 khóa cần 5,31 MiB cho điểm. Phép thử tile chỉ đo lát cuối trên dữ liệu tổng hợp, chưa ghép tất cả lát, chưa đo peak toàn mạng. Nạp tuần tự vẫn cần giải quyết bộ nhớ trung gian bên trong từng lớp. Hai cách nạp toàn mạng còn chờ kiểm tra token, mặt nạ và kết quả trên Android.
