# Mở danh sách báo thức

Chỉ dùng cho yêu cầu xem báo thức rõ nghĩa. Khi người dùng tiếp quản, bộ chọn trả về null. Bộ gọi phải kiểm tra lại trạng thái tiếp quản ngay trước khi gửi Intent. Đo độc lập, chưa nối với dịch vụ Agent.

Từ phone_voice, chạy kiểm tra bằng JDK và chọn Tab A9 qua ANDROID_SERIAL trước khi chạy script. Script mở danh sách báo thức, không đặt hoặc sửa báo thức.

```bash
mkdir -p out/native/intent
javac -d out/native/intent offline/intent/*.java
java -cp out/native/intent IntentBaselineTest
bash offline/intent/measure.sh
```

Trên SM-X110, một lượt am start -W với SHOW_ALARMS trả về WARM, TotalTime 1540 ms và WaitTime 1585 ms. Sau 1 giây, dumpsys window xác nhận AlarmWidgetListActivity của com.sec.android.app.clockpackage có tiêu điểm. Đang chạy phép thử DMA khác cùng lúc, chưa đo thao tác DMA trên cùng màn hình.
