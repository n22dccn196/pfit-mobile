package vn.e07.voice;
public class AlarmRequestTest {
    public static void main(String[] args) {
        for (String text : new String[]{
            "Đặt báo thức lúc sáu giờ ba mươi lăm phút sáng, lặp lại từ thứ Hai đến thứ Sáu, bật rung và đặt tên là Đi học.",
            "Mở Đồng hồ, đặt báo thức 06:35 sáng từ thứ Hai đến thứ Sáu, bật rung, tên Đi học"}) {
            AlarmRequest r = AlarmRequest.parse(text);
            assert r != null && r.vibrate && r.hour == 6 && r.minute == 35 && r.label.equals("Đi học");
            assert r.days.equals(java.util.Arrays.asList(2,3,4,5,6));
        }
        assert AlarmRequest.parse("Đặt báo thức 25:66 từ thứ hai đến thứ sáu bật rung tên Test") == null;
        assert !AlarmRequest.parse("Đặt báo thức 06:35 từ thứ hai đến thứ sáu tên Đi học").vibrate;
        assert AlarmRequest.parse("Tắt báo thức 06:35") == null;
        assert AlarmRequest.parse("Đặt báo thức 07:20 từ thứ ba đến thứ tư bật rung tên Họp").hour == 7;
    }
}
