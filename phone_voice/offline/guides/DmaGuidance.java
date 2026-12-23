package vn.e07.voice;

import java.util.Objects;

/** Offline, advisory guidance for selecting a launcher icon with DMA. */
public final class DmaGuidance {
    private DmaGuidance() {}

    /**
     * Returns compact English instructions for selecting a launcher icon on Home.
     * The label is treated as display text and is never interpreted as a command.
     */
    public static String launch(String label) {
        String target = label == null ? "" : label.trim();
        if (target.isEmpty()) return "On the Home screen, identify the requested app's launcher icon by its visible label, select that icon once, and verify the app opens. Guidance only; do not auto-dispatch.";
        return "On the Home screen, find the launcher icon labeled \"" + target + "\", select that icon once, then verify the requested app is open. Guidance only; do not auto-dispatch.";
    }

    /** Structured Vietnamese guide for the offline launcher selection task. */
    public static Guide vietnameseGuide() {
        return new Guide(
                "launcher.select_on_home",
                "Chọn biểu tượng ứng dụng trên Màn hình chính",
                new String[] {
                        "Quan sát Màn hình chính và tìm biểu tượng có nhãn trùng với ứng dụng được yêu cầu.",
                        "Chọn đúng biểu tượng đó một lần; không mở tìm kiếm hoặc ứng dụng khác để thay thế.",
                        "Kiểm tra ứng dụng được yêu cầu đã mở và đang ở phía trước."
                },
                "Ví dụ đã xác minh: yêu cầu Chrome khớp biểu tượng Chrome trên launcher Sony trong replay d52814f3f.",
                "Ứng dụng có nhãn được yêu cầu đang mở ở phía trước.",
                "Nếu lần chọn đã được gửi nhưng kết quả chưa rõ, quan sát trạng thái hiện tại; không chọn lặp lại.",
                "Chỉ dẫn ngoại tuyến để DMA tham khảo; không tự gửi thao tác chạm hoặc dispatch hành động."
        );
    }

    public static final class Guide {
        public final String id;
        public final String title;
        public final String[] steps;
        public final String verifiedExample;
        public final String postcondition;
        public final String repeatRule;
        public final String dispatchRule;

        private Guide(String id, String title, String[] steps, String verifiedExample,
                      String postcondition, String repeatRule, String dispatchRule) {
            this.id = Objects.requireNonNull(id);
            this.title = Objects.requireNonNull(title);
            this.steps = steps.clone();
            this.verifiedExample = Objects.requireNonNull(verifiedExample);
            this.postcondition = Objects.requireNonNull(postcondition);
            this.repeatRule = Objects.requireNonNull(repeatRule);
            this.dispatchRule = Objects.requireNonNull(dispatchRule);
        }
    }
}
