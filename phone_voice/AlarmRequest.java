package vn.e07.voice;

import java.util.*;
import java.util.regex.*;

/** Parse a single Vietnamese weekday alarm. Other requests go to the normal planner. */
final class AlarmRequest {
    final int hour, minute;
    final String label;
    final boolean vibrate;
    final ArrayList<Integer> days = new ArrayList<>();

    private AlarmRequest(int hour, int minute, String label, int first, int last, boolean vibrate) {
        this.vibrate = vibrate;
        this.hour = hour;
        this.minute = minute;
        this.label = label;
        for (int day = first; day <= last; day++) days.add(day);
    }

    private static final String[] DIGITS = {"không","một","hai","ba","bốn","năm","sáu","bảy","tám","chín"};
    private static int number(String s) {
        if (s.matches("[0-9]{1,2}")) return Integer.parseInt(s);
        for (int i = 0; i < 60; i++) {
            int unit = i % 10;
            String n = i < 10 ? DIGITS[i] : (i < 20 ? "mười" : DIGITS[i / 10] + " mươi")
                    + (unit == 0 ? "" : " " + (unit == 5 ? "lăm" : unit == 1 && i > 20 ? "mốt" : DIGITS[unit]));
            if (s.equals(n)) return i;
        }
        return -1;
    }

    static AlarmRequest parse(String input) {
        String text = input.trim().replaceAll("[,;.!]+", " ").trim().replaceAll("\\s+", " ");
        Matcher m = Pattern.compile("(?iu)(?:mở đồng hồ )?đặt báo thức (?:lúc )?(.+?)(?: giờ |:|h)(.+?)"
                + "(?: phút)?(?: (sáng|chiều|tối))? (?:lặp lại )?từ thứ (\\S+) đến thứ (\\S+)"
                + "(?: hàng tuần)?( bật rung)? (?:và )?(?:đặt )?tên (?:là )?(.{1,60})").matcher(text);
        if (!m.matches()) return null;
        int hour = number(m.group(1).toLowerCase(Locale.ROOT));
        int minute = number(m.group(2).toLowerCase(Locale.ROOT));
        int first = "tư".equalsIgnoreCase(m.group(4)) ? 4 : number(m.group(4).toLowerCase(Locale.ROOT));
        int last = "tư".equalsIgnoreCase(m.group(5)) ? 4 : number(m.group(5).toLowerCase(Locale.ROOT));
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || first < 2 || last > 7 || first > last) return null;
        if (m.group(3) != null) {
            if (hour > 12) return null;
            hour = hour % 12 + ("sáng".equalsIgnoreCase(m.group(3)) ? 0 : 12);
        }
        String label = m.group(7).replaceAll("^[“\\\"]|[”\\\"]$", "").trim();
        if (label.isEmpty() || label.matches("(?iu).* (rồi|sau đó|và) .*")) return null;
        return new AlarmRequest(hour, minute, label, first, last, m.group(6) != null);
    }
}
