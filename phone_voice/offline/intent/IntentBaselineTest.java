public final class IntentBaselineTest {
    public static void main(String[] args) {
        for (String s : new String[]{"Xem danh sách báo thức", "mo bao thuc", "Show alarms"}) {
            if (!IntentBaseline.ALARMS.equals(IntentBaseline.resolve(s, false))) throw new AssertionError(s);
            if (IntentBaseline.resolve(s, true) != null) throw new AssertionError(s);
        }
        for (String s : new String[]{null, "Mở đồng hồ", "Đừng mở báo thức", "Mở báo thức rồi gọi mẹ", "Tắt báo thức"})
            if (IntentBaseline.resolve(s, false) != null) throw new AssertionError(s);
        System.out.println("11 checks passed");
    }
}
