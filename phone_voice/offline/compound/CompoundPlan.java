package vn.e07.voice;

import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.regex.*;

/** Produces plans only. A caller must verify each action before marking it complete. */
public final class CompoundPlan {
    public final LocalDateTime alarm;
    public final String note;
    private CompoundPlan(LocalDateTime alarm, String note) {
        this.alarm = alarm;
        this.note = note;
    }

    private static final Pattern NOTE = Pattern.compile(
        "(?iu)(.+?)(?:,? (?:và |rồi |còn |sau đó )?)(?:tạo )?ghi chú(?::| là| giúp mình)? (.+)");
    private static final Pattern EARLY = Pattern.compile(
        "(?iu)(?:sáng )?mai (?:tôi |mình )?(?:cần |phải )?(?:đi học|đi làm|có mặt) lúc (.+?),? (?:hãy )?"
        + "(?:đánh thức tôi|gọi tôi dậy|đặt báo thức) trước (.+?) (tiếng|giờ|phút)");
    private static final Pattern DIRECT = Pattern.compile(
        "(?iu)(sáng thứ hai )?(?:tạo|đặt) (?:báo thức|chuông) (?:lúc )?(.+?)(?: (sáng|chiều|tối))?(?: (mai|hôm nay))?");
    private static final Pattern CLOCK = Pattern.compile(
        "(.+?)(?: giờ|:|h)(?: ?(.+?)(?: phút)?)?");
    private static int number(String s) {
        if (s.matches("[0-9]{1,2}")) return Integer.parseInt(s);
        String[] words = {"không","một","hai","ba","bốn","năm","sáu","bảy","tám","chín","mười"};
        for (int i = 0; i < words.length; i++) if (s.equals(words[i])) return i;
        return -1;
    }

    /** A single Android SET_ALARM without weekdays fires at the next occurrence. */
    public boolean isNextOccurrence(LocalDateTime now) {
        LocalDateTime next = now.toLocalDate().atTime(alarm.toLocalTime());
        if (!next.isAfter(now)) next = next.plusDays(1);
        return next.equals(alarm);
    }

    public static CompoundPlan parse(String speech, LocalDateTime now) {
        String text = speech.trim().replaceAll("\\s+", " ").replaceFirst("[.!]$", "");
        Matcher split = NOTE.matcher(text);
        if (!split.matches()) return null;
        String left = split.group(1).toLowerCase(Locale.ROOT);
        String note = split.group(2).trim();
        if (note.isEmpty() || note.matches("(?iu).*(đừng|hủy|khoan|rồi đặt|sau đó).*")) return null;
        Matcher early = EARLY.matcher(left), direct = DIRECT.matcher(left);
        String raw, period = "";
        int lead = 0;
        java.time.LocalDate day = now.toLocalDate();
        if (early.matches()) {
            raw = early.group(1);
            day = day.plusDays(1);
            int amount = number(early.group(2));
            if (amount <= 0) return null;
            lead = amount * (early.group(3).equals("phút") ? 1 : 60);
        } else if (direct.matches()) {
            raw = direct.group(2);
            period = direct.group(3);
            if (direct.group(1) != null) {
                if (direct.group(4) != null) return null;
                day = day.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            } else if ("mai".equals(direct.group(4))) day = day.plusDays(1);
            else if (direct.group(4) == null) return null;
        } else return null;
        Matcher clock = CLOCK.matcher(raw);
        if (!clock.matches()) return null;
        int h = number(clock.group(1));
        String minutes = clock.group(2);
        int m = minutes == null ? 0 : minutes.equals("rưỡi") ? 30 : number(minutes);
        if (h < 0 || h > 23 || m < 0 || m > 59) return null;
        if (period != null && !period.isEmpty()) {
            if (h > 12) return null;
            h = h % 12 + (period.equals("sáng") ? 0 : 12);
        }
        LocalDateTime alarm = day.atTime(h, m).minusMinutes(lead);
        return alarm.isAfter(now) ? new CompoundPlan(alarm, note) : null;
    }
}
