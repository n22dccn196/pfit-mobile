package vn.e07.voice;

import java.util.Locale;

/** Local decisions only. Never accept an approval bit from the remote model. */
final class AutoPolicy {
    static final String CALC = "com.sec.android.app.popupcalculator";
    static final String MAPS = "com.google.android.apps.maps";
    static final String VIDEO = "com.google.android.youtube";
    static final String SETTINGS = "com.android.settings";


    static boolean autoApprove(boolean continuous, String reason) {
        return continuous && ("low_confidence".equals(reason) || "sensitive".equals(reason));
    }

    static boolean calculation(String goal) {
        String g = goal.toLowerCase(Locale.ROOT).trim();
        return g.matches(".*(máy tính|calculator|calculate|phép tính|cộng|nhân với|chia cho|trừ).*")
            || g.matches("tính .*") || g.matches(".*[0-9] *[+*/×÷−-] *[0-9].*");
    }

    static boolean equalsKey(String label) {
        return label.trim().matches("(?iu)(=|tính toán|bằng|equals|calculate)");
    }

    static boolean navigation(String pkg, String op, String name, String view, boolean toggle) {
        if (VIDEO.equals(pkg) && op.equals("tap") && view.equals(VIDEO + ":id/close_button")
                && name.trim().toLowerCase(Locale.ROOT).matches("đóng|close|đóng bảng quảng cáo|close ad panel")) return true;
        if (VIDEO.equals(pkg) && op.equals("tap") && view.equals(VIDEO + ":id/skip_ad_button")) return true;
        if (toggle || !(MAPS.equals(pkg) || VIDEO.equals(pkg))) return false;
        String id = view.substring(view.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (VIDEO.equals(pkg) && op.equals("tap") && name.trim().matches("(?iu)xóa|clear|clear text")
                && id.matches("search_(edit_text_)?(clear|clear_button|clear_text|clear_icon)|clear_search(_button|_query)?")) return true;
        // YouTube groups the title, duration and channel into one accessible result.
        if (VIDEO.equals(pkg) && op.equals("tap") && id.matches("|video_title|thumbnail|title")
                && !name.trim().toLowerCase(Locale.ROOT).matches(
                    "(?s)^(xóa|gửi|mua|gọi|đăng ký|thanh toán|chia sẻ|delete|purchase|buy|send|share|subscribe|call)\\b.*")
                && name.toLowerCase(Locale.ROOT).matches(
                "(?s).+ - [0-9]+ (tiếng|giờ|phút|giây|hours?|minutes?|seconds?)(, [0-9]+ (phút|giây|minutes?|seconds?)){0,2} - .+")) return true;
        String key = (name + " " + view).toLowerCase(Locale.ROOT);
        if (key.matches("(?s).*(đăng|gửi|gọi|mua|trả tiền|thanh toán|xóa|báo cáo|chia sẻ|đặt chỗ|lưu|bình luận|đánh giá|tài khoản|subscribe|publish|upload|checkout|comment|report|send|delete|share|purchase|call|payment|account|book now).*"))
            return false;
        if (op.equals("tap") && name.trim().toLowerCase(Locale.ROOT).matches("đóng|đóng bảng quảng cáo|đóng quảng cáo|bỏ qua quảng cáo|close ad panel|close ad|skip ads?|close|dismiss|để sau|not now|bỏ qua|skip")) return true;
        if (VIDEO.equals(pkg) && op.equals("tap") && name.trim().matches("(?isu).+ - [0-9]+ videos?")) return true;
        if (VIDEO.equals(pkg) && op.equals("tap") && id.matches("title|watch_while_time_bar_view_overlay|player_control_play_pause_replay_button|player_view_overlay|play_pause_button")) return true;
        if (op.equals("tap"))
            return key.matches("(?s).*(tìm kiếm|search|suggestion|result|thumbnail|video_title|đường đi|directions|tuyến đường|xem thêm|more results|bản đồ|phát video).*");
        return op.equals("type") && key.matches("(?s).*(tìm kiếm|search|omnibox).*");
    }

    // Shortcuts used only when continuous execution is off.
    static boolean automatic(String pkg, String op, String label, String viewId,
                             boolean editable, boolean toggle, boolean searchEntered) {
        if (toggle) return false;
        String name = label.trim().toLowerCase(Locale.ROOT);
        String id = viewId.substring(viewId.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        boolean tap = op.equals("tap");
        if (CALC.equals(pkg))
            return tap && (equalsKey(name) || name.matches("[0-9+×÷−.,%()*/-]|cộng|trừ|nhân|chia|xóa|xóa lùi|clear|plus|minus|backspace|phần trăm|dấu phẩy|dấu chấm|ngoặc đơn"));
        if (name.matches(".*(gửi|thanh toán|gọi điện|xóa|mua |chia sẻ|đăng ký|subscribe|purchase|delete|send|share|pay now).*"))
            return false;
        boolean search = name.matches("(tìm kiếm|search)( trên youtube| here| địa điểm| ở đây| youtube)?")
            || id.matches("search(_box|_bar|_edit_text|_button|_query|_field|_box_edit_text|_omnibox_text|_text)?|searchbox|searchboxinput|search_src_text|search_query_input|.*_search_box");
        if (op.equals("enter")) return editable && searchEntered;
        if (op.equals("type")) return editable && search;
        if (!tap) return false;
        if (search && (editable || MAPS.equals(pkg))) return true;
        if (SETTINGS.equals(pkg))
            return name.matches("pin|battery|màn hình|display|kết nối|connections|wi-fi|thông tin máy tính bảng");
        if (MAPS.equals(pkg))
            return name.matches("đường đi|directions|khám phá|explore|xem bản đồ|show map|tìm kiếm tại đây")
                || id.matches("search_result_title|suggestion_title");
        if (VIDEO.equals(pkg))
            return name.matches("trang chủ|home|shorts|video|videos|tạm dừng|phát|play|pause")
                || id.matches("video_title|thumbnail|suggestion_text|search_suggestion");
        return false;
    }
}
