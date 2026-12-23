package vn.e07.voice;

import java.util.Arrays;
import java.util.Collections;

public final class GuideCatalogTest {
    private static int checks;
    private static void check(boolean b) { if (!b) throw new AssertionError("check " + (++checks)); checks++; }
    public static void main(String[] args) {
        GuideCatalog.Result alarm = GuideCatalog.select("Đặt báo thức lúc 7 giờ sáng");
        check(alarm != null && alarm.guideId.equals("alarm.create"));
        check(alarm.missingSlots.isEmpty());
        check(alarm.slots.get("time").equals("7 giờ sáng"));
        GuideCatalog.Result missing = GuideCatalog.select("Đặt báo thức");
        check(missing != null && missing.missingSlots.contains("time"));
        GuideCatalog.Result note = GuideCatalog.select("Ghi chú mang theo sạc giúp tôi");
        check(note != null && note.guideId.equals("notes.create"));
        check(note.slots.get("text").equals("mang theo sạc"));
        check(GuideCatalog.select("Đừng đặt báo thức lúc 7 giờ") == null);
        check(GuideCatalog.select("Đặt báo thức lúc 7 giờ rồi gửi tin nhắn") == null);
        check("Chợ Bến Thành".equals(GuideCatalog.select("Chỉ đường đến Chợ Bến Thành").slots.get("destination")));
        check("Mang USB".equals(GuideCatalog.select("Ghi chú Mang USB").slots.get("text")));
        check(GuideCatalog.guidance("Ghi chú").isEmpty());
        check(GuideCatalog.guidance("Đừng đặt báo thức lúc 7 giờ").isEmpty());
        check(GuideCatalog.guidance("Ghi chú Mang USB").contains("Không lặp"));
        check(GuideCatalog.guidance("Lệnh khác").isEmpty());
        System.out.println("GuideCatalogTest checks=" + checks + " PASS");
    }
}
