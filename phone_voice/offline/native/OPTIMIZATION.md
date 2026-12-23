# Tăng tốc DMA-2B trên Galaxy Tab A9 SM-X110

Ưu tiên đo và tối ưu các lớp ngôn ngữ trên CPU. Giữ DMA chọn hành động và phần tử từ toàn bộ lựa chọn hợp lệ. Khi giao diện thay đổi, DMA cần quan sát lại và kiểm tra kết quả trước khi lặp một thao tác ghi. Các thử nghiệm dưới đây đều dùng trọng số có sẵn.

## Mốc đã đo

Cùng mẫu compact-guided 2.689 token, [kernel chuẩn](sm-x110.txt) mất 917,38 giây và [repack trong chế độ máy bay](sm-x110-flight.txt) mất 311,86 giây đến tensor cuối. Tỷ số 2,94 lần gồm cả khác biệt tải và điều kiện chạy theo [biên bản](README.md). Lượt sau hoàn thành projector ở giây 21,83. Khoảng 290 giây còn lại chiếm 93% thời gian, nên chỉ lưu kết quả ảnh cũng tiết kiệm tối đa khoảng 7% nếu giữ nguyên chuỗi token và chi phí khác.

[JNI](sm-x110-jni.txt) ghi 337,65 giây, RSS đỉnh 286.568 KiB, chọn click vào phần tử 13 như [FP32](cpu.json). Đây là một mẫu dựng sẵn, chưa đo từ lúc nhận màn hình mới tới khi thực thi.

## Thứ tự thử nghiệm đề xuất

1. **CPU và attention.** Dùng [probe.cpp](probe.cpp) đo riêng thời gian đóng gói Q4_0, nhân ma trận ggml, FFN và attention. So sánh repack bật/tắt xen kẽ cùng số luồng, cùng chính sách stream. Nếu đóng gói tốn đáng kể, thử lưu ma trận đã sắp xếp theo phiên bản ggml và CPU, đo thêm RSS. Với attention, thử tích vô hướng NEON và xử lý theo khối. Giữ cửa sổ nhân quả 256 token ở type 2 và mặt nạ nhóm câu hỏi ở type 1. Đối chiếu tensor sau từng lớp trước khi đo toàn mạng.
2. **Đầu vào.** [Thiết kế compact](README.md) đổi đồng thời chiều rộng ảnh 720 xuống 352 và danh sách ứng dụng 444 xuống 32. Chạy đủ bốn tổ hợp, cố định hướng dẫn và 48 phần tử UI. Đo số token, độ trễ và tỷ lệ còn ứng dụng đích. Giữ đủ ứng dụng khi triển khai nếu bộ lọc có thể loại đáp án. Kiểm tra riêng chữ nhỏ và vị trí chạm.
3. **Bộ nhớ đệm.** [JNI hiện giải phóng ánh xạ sau mỗi lần gọi](INTEGRATION.md). Thử giữ ánh xạ trong phiên và lưu đầu ra projector theo ảnh, cấu hình tiền xử lý và phiên bản model. Không tái sử dụng KV tiền tố qua màn hình mới vì [attention type 1](probe.cpp) cho phép token trạng thái nhìn về sau. Chạy lại DMA với cây UI và mục tiêu hiện tại.
4. **Lượng tử hóa.** [pack.py](pack.py) và [probe.cpp](probe.cpp) đã dùng Q4_0 cho ma trận lớn. Chỉ thử định dạng ít bit hơn khi có kernel ARM tương thích. So cả chi phí chuyển đổi, sai lệch điểm và thay đổi lựa chọn so với FP32. Dung lượng tệp riêng lẻ chưa cho biết độ trễ.
5. **GPU và NPU.** Thử [Vulkan của ggml b6000](https://github.com/ggml-org/llama.cpp/tree/b6000/ggml/src/ggml-vulkan) với một lớp đại diện, tính cả đồng bộ và chuyển dữ liệu cho các toán tử C++ ngoài ggml. Chưa có bằng chứng thiết bị chạy được đường này hoặc có NPU khả dụng cho DMA. [Android NDK](https://developer.android.com/ndk/guides/neuralnetworks) ghi NNAPI đã bị đánh dấu lỗi thời từ Android 15. Chỉ đầu tư chuyển mô hình khi xác nhận được driver, toán tử hỗ trợ và thực thi trên phần cứng đích.

Đo riêng lần đầu và các lần tiếp theo trên cùng máy, ghi nhiệt độ, số lượt, trung vị, RSS đỉnh và kết quả [đối chiếu](compare.py). Chỉ chọn cấu hình sau khi kiểm tra nhiều màn hình, gồm ca đổi mục tiêu trên cùng ảnh và ca đổi nội dung sau thao tác. Chưa có số đo cho các cải tiến đề xuất.

## Quyết định Q28B, Q29C, Q30C

DMA trên Samsung chọn hành động trong cả hai chế độ. Khi LLM trên RTX 3060 Ti trả lời được, lấy kế hoạch từ LLM. Chỉ khi mất kết nối với LLM mới tìm trong kho kỹ năng cục bộ. Đưa cho DMA hướng dẫn tiếng Việt, các bước có cấu trúc, ví dụ đã xác minh và điều kiện kiểm tra kết quả. DMA có thể chọn công cụ Android native hoặc thao tác giao diện. Khi kết nối thay đổi, giữ lịch sử và đối chiếu trạng thái trước khi ghi tiếp. Không huấn luyện lại.

Bản 0.3.36 còn khác thiết kế. [PhoneService.begin](../../PhoneService.java) gọi trực tiếp các nhánh báo thức, mở ứng dụng, chỉ đường và ghi chú trước quyết định DMA. GuideCatalog có thể đưa gợi ý vào bộ nhớ gửi lên máy chủ. Cần kiểm tra hai chế độ bằng cùng một mục tiêu và ghi nguồn chỉ dẫn, quyết định DMA, công cụ thực thi và bằng chứng kết quả ở mỗi bước.

## Đo riêng attention trên SM-X110

Từ phone_voice chạy `ANDROID_SERIAL=TAB_SERIAL bash offline/native/attention_bench.sh` với NDK r27c và compact-guided.input. [Bài đo](attention_bench.cpp) dùng 128 hàng truy vấn, một luồng, 2.689 token, mặt nạ nhóm lấy từ mẫu thật. Q, K, V là số giả lập cố định. Bản thử dùng NEON cho tích vô hướng và bỏ cộng giá trị ở vị trí bị che. Đảo thứ tự chạy sau mỗi lượt.

| Lượt | Gốc (ms) | Bản thử (ms) |
|---|---:|---:|
| 1 | 124.947 | 88.865 |
| 2 | 123.499 | 88.939 |
| 3 | 123.383 | 88.867 |
| 4 | 122.829 | 88.786 |
| 5 | 123.248 | 88.813 |
| 6 | 124.911 | 88.966 |
| 7 | 123.855 | 89.158 |

Trung vị 123,499 và 88,867 ms, giảm 28,0%. Sai số L2 tương đối 5,46 × 10⁻⁷. Chưa đo tác động đến quyết định DMA hoặc tổng thời gian JNI. Phép thử kế tiếp cần so sánh hành động, phần tử và thời gian toàn mô hình trên cùng mẫu với cùng cấu hình luồng.
