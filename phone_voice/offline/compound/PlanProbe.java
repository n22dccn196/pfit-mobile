package vn.e07.voice;

import java.time.LocalDateTime;

public class PlanProbe {
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-23T10:00");
    static void check(String speech, String expected) {
        CompoundPlan result = CompoundPlan.parse(speech, NOW);
        String actual = result == null ? "-" : result.alarm + "|" + result.note;
        if (!actual.equals(expected)) throw new AssertionError(speech + " => " + actual);
        System.out.println(actual);
    }
    public static void main(String[] args) {
        check("Sáng mai tôi cần đi học lúc bảy giờ, hãy đánh thức tôi trước một tiếng và tạo ghi chú những thứ cần mang theo.",
              "2026-12-24T06:00|những thứ cần mang theo");
        check("Mai mình đi làm lúc 00:15 đặt báo thức trước 30 phút và ghi chú vé xe", "2026-12-23T23:45|vé xe");
        check("Đặt báo thức lúc 7 giờ 15 sáng mai và ghi chú là họp với cô Lan.", "2026-12-24T07:15|họp với cô Lan");
        check("Tạo báo thức 18:40 hôm nay, ghi chú: đón bé ở trường.", "2026-12-23T18:40|đón bé ở trường");
        check("Sáng thứ Hai đặt chuông 6 giờ rưỡi, còn ghi chú giúp mình mua thuốc.", "2026-12-28T06:30|mua thuốc");
        check("Đừng đặt báo thức 7 giờ và đừng ghi chú gì cả.", "-");
        check("Đặt báo thức 08:30 hôm nay và ghi chú đã trễ", "-");
        check("Đặt báo thức 07:99 mai và ghi chú sai giờ", "-");
        System.out.println("PASS 8");
    }
}
