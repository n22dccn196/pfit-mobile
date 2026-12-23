public final class GuideTest {
    static int checks;
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("case "+(checks+1));
        checks++;
    }
    public static void main(String[] args) {
        for (String phrase : new String[]{"Mở đồng hồ", "Bật ứng dụng đồng hồ giúp tôi", "mo dong ho"}) {
            Guide g=Guide.select(phrase);
            check(g.next(false,false).equals("Open Clock"));
            check(g.next(true,false).equals("DONE"));
        }
        Guide alarm=Guide.select("Cho tôi xem báo thức");
        check(alarm.next(false,false).equals("Open Clock"));
        check(alarm.next(true,false).equals("Tap the Alarms tab"));
        check(alarm.next(true,true).equals("DONE"));
        check(alarm.canLearn(true,true));
        alarm.takeOver();
        check(!alarm.canLearn(true,true));
        check(alarm.next(true,true).equals("STOP"));
        check(!Guide.select("Xem báo thức").canLearn(true,false));
        check(Guide.select("Tắt báo thức")==null);
        check(Guide.select("Mở YouTube tìm nhạc")==null);
        check(Guide.select("Mở đồng hồ rồi gọi mẹ")==null);
        check(Guide.select("Đừng mở đồng hồ")==null);
        Guide calc=Guide.select("Tính 125 nhân 36");
        check(calc.next(false,false).equals("Open Calculator"));
        check(calc.next(true,false).equals("Calculate 125 * 36"));
        check(!calc.canLearn(true,false));
        check(calc.resultMatches("4500") && !calc.resultMatches("450"));
        check(Guide.select("Tính 5 nhân 2 rồi gửi kết quả")==null);
        System.out.println("offline guide checks="+checks+" PASS");
    }
}
