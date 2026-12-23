package vn.e07.voice;

public final class CompoundPlanTest {
    public static void main(String[] args) {
        java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 12, 23, 9, 0);
        CompoundPlan plan = CompoundPlan.parse(
                "Tạo báo thức 18:40 hôm nay, ghi chú: đón bé ở trường.", now);
        assert plan != null;
        assert plan.alarm.equals(java.time.LocalDateTime.of(2026, 12, 23, 18, 40));
        assert plan.isNextOccurrence(now);
        CompoundPlan tomorrow = CompoundPlan.parse("Đặt báo thức lúc 6 giờ 30 sáng mai, sau đó ghi chú nhớ mang laptop", now);
        assert tomorrow != null && tomorrow.isNextOccurrence(now);
        assert !tomorrow.isNextOccurrence(now.withHour(1));
        assert !plan.isNextOccurrence(plan.alarm);
        assert plan.note.equals("đón bé ở trường");
        assert CompoundPlan.parse("ghi chú là gọi cho mẹ", now) == null;
    }
}
