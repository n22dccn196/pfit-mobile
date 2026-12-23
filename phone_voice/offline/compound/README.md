# Phân rã câu lệnh tiếng Việt khi không có mạng

APK đã dùng CompoundPlan cho câu lệnh báo thức kèm ghi chú. Bài thử PlanProbe độc lập không ghi vào Đồng hồ hay Ghi chú. Không dùng máy chủ suy luận hay huấn luyện.

## Quy trình

1. [Kho chỉ dẫn](../guides/starter_vi.json) mô tả tham số, thứ tự thao tác và điều kiện kiểm tra. [Tập câu thử](../trials/cases.jsonl) do Luna chuẩn bị có cả yêu cầu hủy và sửa lời. Dữ liệu sinh tự động không phải thao tác mẫu đã thực hiện trên máy.
2. [GuideSearch](../guides/GuideSearch.java) so sánh embedding với từng chỉ dẫn rồi áp dụng điều kiện ngôn ngữ. Sau mã ca thử là ứng viên gần nhất, ứng viên sau lọc và thời gian kèm ghi chú nếu tách được. Nếu phân tích được rõ thứ tự và giờ thì ưu tiên kết quả phân tích. Dấu trừ nghĩa là chưa chọn được. Ứng viên chỉ dùng để tìm chỉ dẫn. Không cho phép một điểm tương đồng tự kích hoạt ghi dữ liệu.
3. [CompoundPlan](CompoundPlan.java) là thử nghiệm tách riêng báo thức và nội dung ghi chú. Có thể chạy riêng để kiểm tra phép tính ngày giờ độc lập với xếp hạng embedding. Chỉ xử lý một số cách nói, chưa hiểu toàn bộ biến thể do Luna sinh.
4. Ví dụ với mốc giả lập 10 giờ ngày 23/12/2026, “Sáng mai tôi cần đi học lúc bảy giờ, hãy đánh thức tôi trước một tiếng và tạo ghi chú những thứ cần mang theo” cho giờ 06:00 ngày 24/12 và nội dung nguyên văn “những thứ cần mang theo”. Muốn lập danh sách cụ thể, cần có vật dụng trong câu hoặc chỉ dẫn đã lưu. Chưa sinh nội dung tùy ý.
5. Khi tích hợp, bộ thực thi cần kiểm tra khả năng của từng ứng dụng. Lệnh đặt báo thức chỉ có giờ và phút không đủ để đảm bảo đúng ngày. Phải đối chiếu sau khi lưu. Khi một bước thất bại, chỉ tiếp tục các bước độc lập, báo rõ kết quả từng phần. Sau Take Over cần đọc lại trạng thái. Không lặp thao tác ghi chưa xác minh.

## Chạy lại từ phone_voice

```bash
bash offline/compound/test.sh
export ANDROID_SERIAL=TAB_SERIAL
bash offline/compound/test.sh device
bash offline/guides/check_device.sh
```

Hai lệnh cuối dùng ADB qua USB, không tự thay đổi mạng. Để đo offline cần kiểm tra riêng chế độ máy bay và mạng mặc định. Phép thử embedding cần tệp score và mô hình đã nêu ở [offline/route](../route/README.md). Tệp classes.dex được tạo bằng D8 đã tải từ quá trình build Android.

## Giới hạn

Dữ liệu thử đã được xem trong lúc viết quy tắc. Không suy rộng thành độ chính xác trên câu lệnh mới. Chưa có chuỗi tự động chạy từ nhận giọng nói đến kiểm tra hai thao tác trên thiết bị. Không coi các lượt lập kế hoạch là video demo hoàn thành.

## Kết quả trên SM-X110 ngày 23/12/2026

Máy bay bật, không có mạng mặc định. Tám ca trong PlanProbe qua trên Android và JVM. Bảy chỉ dẫn ban đầu của Luna đã được bổ sung một mẫu phân biệt thứ tự. Tám mẫu sinh ra 76 câu thử. Đây là dữ liệu đầu vào, chưa phải 76 lần thực thi.

[Bảng chọn chỉ dẫn](../guides/sm-x110.tsv) gồm 10 câu trên máy. Ba câu báo thức kèm ghi chú cho ra đủ giờ và nội dung với đồng hồ giả lập. Câu tự sửa từ 07:00 sang 20:00 bị bỏ qua. Hai yêu cầu điều hướng sang danh sách báo thức và bật chế độ máy bay chưa có kế hoạch. Lệnh mở ứng dụng ghi chú và tạo nội dung chỉ chọn được nhóm ghi chú. Không lưu dữ liệu thật. Chưa tự động rút quy trình từ lịch sử thao tác.
