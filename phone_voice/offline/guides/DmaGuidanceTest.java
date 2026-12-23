package vn.e07.voice;

public final class DmaGuidanceTest {
    private static int checks;
    private static void check(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("check " + checks);
    }

    public static void main(String[] args) {
        String chrome = DmaGuidance.launch("Chrome");
        check(chrome.contains("Home screen"));
        check(chrome.contains("launcher icon labeled \"Chrome\""));
        check(chrome.contains("once"));
        check(chrome.contains("verify"));
        check(chrome.contains("do not auto-dispatch"));
        check(DmaGuidance.launch("  Settings  ").contains("\"Settings\""));
        check(DmaGuidance.launch(null).contains("launcher icon"));
        check(DmaGuidance.launch(" ").contains("do not auto-dispatch"));

        DmaGuidance.Guide guide = DmaGuidance.vietnameseGuide();
        check("launcher.select_on_home".equals(guide.id));
        check(guide.steps.length == 3);
        check(guide.steps[0].contains("Màn hình chính"));
        check(guide.steps[1].contains("một lần"));
        check(guide.verifiedExample.contains("Chrome"));
        check(guide.verifiedExample.contains("d52814f3f"));
        check(guide.postcondition.contains("đang mở ở phía trước"));
        check(guide.repeatRule.contains("không chọn lặp lại"));
        check(guide.dispatchRule.contains("không tự gửi"));
        System.out.println("DmaGuidanceTest checks=" + checks + " PASS");
    }
}
