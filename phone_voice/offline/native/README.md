# Chạy thử DMA-2B trên Tab A9

Đây là chương trình thử cho đúng mẫu AndroidControl tập 27 bước 1 trong bản 7f86675. Thiết bị tính 14 lớp ảnh, projector, 24 lớp ngôn ngữ, chuẩn hóa cuối và điểm hành động cùng phần tử. Máy tính tạo sẵn token, patch ảnh, vị trí xoay, nhóm câu hỏi và các hàng trọng số đầu ra của lựa chọn. Các hàng này chứa trọng số cho tất cả lựa chọn của hai câu hỏi, không chứa đáp án đúng. Bộ đọc chỉ tính hai câu hỏi đầu của mẫu, bỏ status khi chọn hành động như example.py. Phần giải mã đầy đủ trên Python dùng lại tensor cuối từ thiết bị. Chưa tích hợp vào APK.

Chạy từ phone_voice với môi trường Python và nguồn đã kiểm SHA-256 theo [et](../et/README.md). Dùng toolchain và ggml b6000 theo [route](../route/README.md). Chỉ dùng bộ dữ liệu và tệp nhị phân tự tạo từ nguồn đã kiểm. Biến ANDROID_SERIAL chọn Tab A9. Thư mục out/native cần khoảng 1,4 GB trống. Mỗi lượt dùng một thư mục tạm trên máy.

```bash
set -e
p=out/et/env/bin/python
export OMP_NUM_THREADS=8 HF_HUB_OFFLINE=1
"$p" offline/et/reference_dma.py --compact
"$p" offline/native/pack.py
"$p" offline/native/fixture.py compact-guided compact-goal guided goal
bash offline/native/build.sh
bash offline/native/run.sh compact-guided stream
"$p" offline/native/fixture.py --decode compact-guided
"$p" offline/native/compare.py
```

Mỗi lần đổi chính sách, lưu riêng tệp hidden và JSON trước khi chạy lại cùng đầu vào. stream và mapped đều ánh xạ toàn bộ tệp. stream yêu cầu kernel bỏ các trang đã đọc sau mỗi lớp, mapped để hệ điều hành quản lý. Không ép hệ điều hành giữ mọi trang trong RAM. Đo peak bằng getrusage và RSS theo lớp qua procfs. Các ma trận lớn dùng Q4_0 nhóm 32, phần còn lại FP32. Khác định dạng của phép thử FFN ExecuTorch trước đây. Thử nghiệm dùng 4 luồng. Chỉ giữ một hàng điểm attention cho mỗi luồng, xử lý FFN theo nhóm 256 token.

## Điều kiện so sánh

[Đối chứng CPU FP32](cpu.json) giữ nguyên thứ tự 48 phần tử giao diện cho cả bốn chế độ. guided và goal dùng ảnh rộng 720 px, danh sách 444 ứng dụng. compact dùng ảnh rộng 352 px và 32 ứng dụng xếp theo từ trùng với mục tiêu rồi trả về thứ tự gốc. Hai thay đổi đi cùng nhau nên chưa tách riêng được ảnh hưởng. Thu gọn có thể loại nhầm ứng dụng cần mở. Chạy python offline/native/summary.py để so token đầu vào với danh sách gốc cho từng chế độ.

Khi bật DMA_REPACK=1 trước bash offline/native/run.sh, ggml b6000 sắp lại từng ma trận Q4_0 trong RAM cho nhân ARM. Biến này mặc định tắt để tái hiện lượt chạy đầu. Chạy ./probe bench stream trong thư mục đã đẩy dữ liệu lên để đo riêng w1 của FFN đầu với 256 vector sin. Dòng repacked dùng thời gian cộng dồn từ lúc bắt đầu, cần trừ dòng baseline để tính khoảng đo thứ hai. Không dùng một lượt này để suy ra tốc độ toàn mạng.

Kết quả kiểm tra bổ sung trên SM-X110 với phép nhân w1 chạy cùng lúc với lượt đo chính. Lượt thứ nhất mất 762 ms cho kernel chuẩn và khoảng 146 ms cho kernel sắp lại dữ liệu. Lượt thứ hai lần lượt là 543 ms và 205 ms. Sai số L2 tương đối của cả hai là 2,12e-7. Các số này có nhiễu do cạnh tranh CPU và bao gồm chi phí thiết lập. Chưa dùng để kết luận về độ trễ của toàn mô hình.

## Kết quả trên SM-X110

[Lượt đầu compact-guided](sm-x110.txt) dùng stream và kernel chuẩn, chạy trước khi thêm kiểm tra giới hạn và tùy chọn repack. 2.689 token, 1.056 patch, 14 lớp ảnh và 24 lớp ngôn ngữ. Thiết bị chọn click và phần tử 13, xác suất lần lượt 0,999364 và 0,978822. Python đọc tensor cuối cho cùng kết quả và ánh xạ tới (1028, 614). Không gửi thao tác chạm. Đối chứng CPU FP32 cho cùng đầu vào chọn click và phần tử 13 với xác suất 0,999311 và 0,981265.

Từ khi mở tiến trình tới khi ghi tensor cuối mất 917,378 giây. Đỉnh RSS 176.928 KiB (172,78 MiB). Chưa tính tiền xử lý trên máy tính, đẩy dữ liệu và chương trình đọc điểm riêng. Có phép thử Intent và đo w1 chạy xen kẽ. Chưa đo toàn mạng trên ba đầu vào còn lại, chính sách mapped hoặc kernel sắp lại. Chưa thử chế độ máy bay. Mẫu này chỉ đủ xác nhận đường tính toán, độ trễ hiện quá cao cho tương tác trực tiếp.

## Chế độ máy bay trên SM-X110, 23/12/2026

Lượt compact-guided, stream, DMA_REPACK=1 chạy bằng USB với máy bay bật và không có mạng mặc định. Lượt khởi chạy đầu bị ngắt, số liệu thuộc lượt chạy lại hoàn tất. Máy tính đã chuẩn bị đầu vào 2.689 token. Các tệp weights.bin, index, compact-guided.input và compact-guided.head khớp input.sha256. Trong lúc chạy có truyền dữ liệu USB và thử bộ lập kế hoạch Java. Chưa đo độc lập trong điều kiện tải cố định.

[Nhật ký](sm-x110-flight.txt) ghi 311,86 giây đến khi xuất tensor, đỉnh RSS 187.176 KiB. Bộ đọc điểm trên máy chọn click và phần tử 13. Phần giải mã kiểm chứng trên máy tính cho tọa độ (1028, 614), cùng hành động, phần tử và tọa độ với đối chứng CPU FP32. Không phát lệnh chạm. Phép thử vẫn dùng mẫu cố định và chương trình tách rời APK.
