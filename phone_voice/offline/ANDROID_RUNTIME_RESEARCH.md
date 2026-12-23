# Chọn runtime cho DMA-2B trên Samsung Tab A9

**Đề xuất thử ExecuTorch với XNNPACK trên CPU arm64 trước.** Có thể dùng lại ba ma trận và vector của [phép thử Java](README.md) để kiểm tra đường xuất từ PyTorch, đo sai số và xác minh kernel chạy trên máy. Chưa có kết quả đo ba runtime trên SM-X110 hoặc bằng chứng DMA-2B chạy trọn vẹn ở chế độ máy bay.

| Runtime | Cách thử và điều kiện cần kiểm tra |
|---|---|
| [ExecuTorch và XNNPACK](https://docs.pytorch.org/executorch/stable/llm/export-llm.html) | Dùng TorchAO với `8da4w`, bắt đầu với [nhóm 32 trong ví dụ XNNPACK](https://docs.pytorch.org/executorch/stable/backends/xnnpack/xnnpack-quantization.html), thử thêm 64 nếu backend hỗ trợ. Trọng số INT4 đi kèm lượng tử hóa động đầu vào INT8 nên cần đo lại sai số so với BF16. Kiểm tra bảng phân công toán tử khi xuất `.pte` để biết cả ba phép chiếu có chạy qua XNNPACK hay không. |
| [ONNX Runtime Mobile](https://onnxruntime.ai/docs/get-started/with-mobile.html) | Phương án dự phòng nếu xuất được ONNX. [Lượng tử hóa INT4](https://onnxruntime.ai/docs/performance/model-optimizations/quantization.html) áp dụng cho một số toán tử. Kiểm tra các phép chiếu có dạng `MatMul` với ma trận bên phải cố định, sau đó thử nạp và chạy `MatMulNBits` bằng đúng bản Android dự kiến đóng gói. |
| [LiteRT](https://developers.google.com/edge/litert/conversion/pytorch/overview) | Thử chuyển từng mô-đun tương thích `torch.export` sang `.tflite`. Nếu vướng ngay bước `torch.export`, cần xử lý mô-đun trước. Xác minh riêng kiểu trọng số và kernel trên thiết bị trước khi tính lợi ích INT4. |

## Cần chuyển những phần nào

Đã đối chiếu [manifest bản đo 7f86675](https://huggingface.co/api/models/tuanhqv123/DMA-2B/tree/7f86675c93237388ca070d0d2b73cc78e3f5d12b) với [manifest bản 33872bc](https://huggingface.co/api/models/tuanhqv123/DMA-2B/tree/33872bc6dbfd9649028a3770326f4db9c4daa416). Cả hai cùng SHA-256 của model.safetensors với tệp trên Ubuntu, `284229c8a5a56b8a692b7d8b49b2c27097358dfb7748b3097299cd735593f209`. Các tệp config.json, contract.json, modeling_d1.py và runner.py cũng trùng mã đối tượng. Giữ bản 7f86675 để so sánh. Không thấy bản xuất Android sẵn trong hai danh sách tệp gốc.

- **Đầu vào.** [Hợp đồng v4](https://huggingface.co/tuanhqv123/DMA-2B/blob/7f86675c93237388ca070d0d2b73cc78e3f5d12b/contract.json) dùng VA, ảnh và phần tử giao diện. Giữ cách chọn ứng viên, thứ tự ứng dụng, lịch sử và trường instruction như [build_request](../../../E07_DATN_release/source/decision-model-research/serving/d1_api.py#L140). Chỉ dẫn từ kho cục bộ có thể cấp cho trường này. Cây giao diện đơn thuần không tái hiện đầu vào đã huấn luyện.
- **Mạng.** [D1Model](https://huggingface.co/tuanhqv123/DMA-2B/blob/7f86675c93237388ca070d0d2b73cc78e3f5d12b/modeling_d1_lfm3_vl.py) ghép LFM3-VL và System One. [Cấu hình](https://huggingface.co/tuanhqv123/DMA-2B/blob/7f86675c93237388ca070d0d2b73cc78e3f5d12b/config.json) có convolution, full attention, sliding attention và embedding dùng chung. Khi xuất cần kiểm tra kích thước tệp để phát hiện việc nhân đôi embedding.
- **Đầu ra.** [Runner](https://huggingface.co/tuanhqv123/DMA-2B/blob/7f86675c93237388ca070d0d2b73cc78e3f5d12b/runner.py#L346) tạo vị trí và mặt nạ cho các câu hỏi. [slot_logits](https://huggingface.co/tuanhqv123/DMA-2B/blob/7f86675c93237388ca070d0d2b73cc78e3f5d12b/slots.py#L39) dùng `use_cache=False`, chọn trạng thái ẩn theo vị trí và xử lý con trỏ khi có. Phải giữ được phân bố lựa chọn và ánh xạ về phần tử thật. Một bản chatbot LFM chạy được chưa chứng minh phần này. Đơn vị đo là mili giây cho một quyết định.

## Ngân sách bộ nhớ

Đọc header safetensors trên Ubuntu, cộng tích các chiều tensor theo tiền tố. Phần ngôn ngữ ngoài embedding có 1.466.657.536 phần tử, embedding 262.144.000, vision_tower 164.206.336 và multi_modal_projector 25.174.016. Tổng 1.918.181.888. Theo [phép đóng gói thử](export_probe.py), mỗi phần tử INT4 cần 0,5 byte cộng 4/64 byte cho scale. Phần còn lại tính 2 byte. Đây là phép tính giả định, không phải kích thước .pte hoặc đỉnh RAM.

| Phạm vi INT4, phần còn lại BF16 | MiB trọng số ước tính |
|---|---:|
| Chỉ ba ma trận FFN mỗi lớp như phạm vi thử Ubuntu | 2.106 |
| Toàn bộ phần ngôn ngữ ngoài embedding | 1.648 |
| Ngôn ngữ và embedding | 1.289 |
| Tất cả, kể cả ảnh và projector | 1.029 |

Trên SM-X110, `adb shell grep MemAvailable /proc/meminfo` trong lượt nghiên cứu cho 1.090.340 KiB, tức 1.065 MiB. So với hàng cuối chỉ chênh khoảng 36 MiB. RAM khả dụng dao động và không phải giới hạn cứng cho ứng dụng. Cần đo khi có ảnh, tensor trung gian, bộ nhận giọng nói, runtime và ứng dụng đích. [Android có thể thu hồi trang nhớ hoặc dừng tiến trình](https://developer.android.com/topic/performance/memory-management). Giá trị 0,987661 ở [phép đo trước](README.md) chỉ là cosine một vector qua FFN đầu tiên, không phải tỉ lệ chọn đúng.

## Thứ tự thử nghiệm đề xuất

1. Dùng lại vector của [LayerProbe](LayerProbe.java), xuất FFN qua TorchAO và XNNPACK, chạy bằng [Module.load trên Android](https://docs.pytorch.org/executorch/stable/using-executorch-android.html). Ghi phiên bản, kích thước, bảng phân công toán tử, thời gian lạnh và 30 lượt ấm. So với tham chiếu theo đúng kiểu lượng tử hóa. Đầu vào có nhiều vị trí cần được đo riêng.
2. Trước khi xuất cả mạng, kiểm tra một lớp convolution, từng dạng attention và đoạn đọc kết quả có mặt nạ. Thử một màn hình cố định. So sánh mã token, thứ tự phần tử, lớp hành động, mục tiêu, xác suất và quyết định hỏi lại với Python. Nếu sai từ tiền xử lý, sửa phần đó trước khi đánh giá lượng tử hóa.
3. Thử tách encoder ảnh và projector thành một giai đoạn, giữ lại đặc trưng rồi giải phóng mô-đun trước giai đoạn ngôn ngữ. Đo chi phí nạp lại và bộ nhớ thực sự thu hồi. Thu [dumpsys meminfo](https://developer.android.com/tools/dumpsys#meminfo) theo giai đoạn cùng dấu đỉnh bộ nhớ của tiến trình. Nếu không đủ RAM dù đã tách hoặc ứng dụng đích liên tục bị tải lại, ưu tiên thử mô hình nhỏ hơn qua distillation.
4. Đánh giá khi bật chế độ máy bay và tắt Wi-Fi với dữ liệu cục bộ như mở báo thức, tính phép nhân và bấm bộ đếm đúng một lần. So sánh cùng ảnh và mục tiêu có hoặc không có instruction. Tách số lượt tự hoàn thành, cần trợ giúp, tác động lặp và thất bại. [Take Over](Guide.java) cắt lượt cũ. Chỉ đề xuất lưu một chỉ dẫn sau khi xác minh kết quả của đúng mục tiêu. Không suy ra ý định từ thao tác sau tiếp quản.

Phương án vận hành sớm trong lúc chưa có DMA đầy đủ là dùng mẫu đã kiểm chứng cho một số tác vụ offline có điều kiện kết thúc rõ ràng. Khi không có mẫu phù hợp, hỏi người dùng hoặc dừng. Đây là phương án đề xuất, chưa được đo như một Agent offline.
