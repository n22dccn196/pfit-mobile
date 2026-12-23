package vn.e07.voice;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Single, fully specified intents only. Compound requests stay with the planner. */
final class LocalPlan {
    static String clean(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC).trim().replaceAll("\\s+", " ")
                .replaceFirst("(?iu)(?: (?:nhé|giúp tôi|giúp mình))?[.!?]*$", "");
    }

    static String key(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').trim().replaceAll("\\s+", " ");
    }

    static String launch(String goal, List<String> labels) {
        Matcher m = Pattern.compile("(?iu)(?:hãy )?(?:mở|bật|khởi động|open) "
                + "(?:(?:cho|giúp) (?:tôi|mình) )?(?:(?:ứng dụng|app) )?(.+?)(?: lên)?")
                .matcher(clean(goal));
        if (!m.matches()) return null;
        String wanted = m.group(1);
        Set<String> exact = new HashSet<>(), folded = new HashSet<>();
        String normalized = key(wanted);
        for (String entry : labels) {
            int sep = entry.indexOf(" = ");
            if (sep < 1) continue;
            String pkg = entry.substring(0, sep), label = entry.substring(sep+3);
            if (pkg.equals(wanted)) return pkg;
            if (label.equalsIgnoreCase(wanted)) exact.add(pkg);
            else if (key(label).equals(normalized)) folded.add(pkg);
        }
        Set<String> matches = exact.isEmpty() ? folded : exact;
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    static final class Route {
        final String from, to, mode;
        Route(String from, String to, String mode) {
            this.from = from;
            this.to = to;
            this.mode = mode;
        }
    }

    private static final String MODE = "(xe máy|ô tô|xe hơi|đi bộ|xe đạp)";
    static String routeMode(String goal) {
        String text = key(goal);
        if (!text.contains("duong") || !text.contains(" tu ")
                || !text.matches(".* (den|toi) .*")
                || text.matches(".*\\b(roi|sau do|va|dung|khong|tranh|ghe|qua|dat|hen|gui)\\b.*")) return null;
        Matcher m = Pattern.compile("\\b(xe may|o to|xe hoi|di bo|xe dap)\\b").matcher(text);
        if (!m.find()) return null;
        String mode = m.group();
        if (m.find()) return null;
        switch (mode) {
            case "xe may": return "two-wheeler";
            case "di bo": return "walking";
            case "xe dap": return "bicycling";
            default: return "driving";
        }
    }

    // Store just the words surrounding both places, never a recorded tap sequence.
    static String template(String goal, String from, String to) {
        if (from.trim().isEmpty() || to.trim().isEmpty() || from.equalsIgnoreCase(to)) return null;
        String text = clean(goal);
        int a = text.indexOf(from), b = text.lastIndexOf(to);
        if (a < 0 || b <= a + from.length() || text.contains("\t")) return null;
        String prefix = text.substring(0, a), middle = text.substring(a + from.length(), b);
        String suffix = text.substring(b + to.length());
        if (!key(prefix).endsWith(" tu") || !key(middle).matches("den|toi")) return null;
        if (!suffix.isEmpty() && !suffix.matches("(?iu)[, ]+(?:(?:chỉ|tìm) đường|bằng (?:xe máy|ô tô|xe hơi|xe đạp))(?: giúp (?:tôi|mình))?")) return null;
        return prefix + "\t" + middle + "\t" + suffix;
    }

    static Route recall(String goal, String pattern) {
        String mode = routeMode(goal);
        if (mode == null || pattern == null) return null;
        String[] parts = pattern.split("\t", -1);
        if (parts.length != 3) return null;
        Matcher match = Pattern.compile("(?iu)" + Pattern.quote(parts[0]) + "(.+?)"
                + Pattern.quote(parts[1]) + "(.+?)" + Pattern.quote(parts[2])).matcher(clean(goal));
        if (!match.matches() || template(goal, match.group(1), match.group(2)) == null) return null;
        return new Route(match.group(1), match.group(2), mode);
    }

    static Route route(String goal) {
        String text = clean(goal);
        if (text.matches("(?iu).*\\b(rồi|sau đó|và|đừng|không|tránh|ghé|qua)\\b.*")) return null;
        Matcher m = Pattern.compile("(?iu)(?:hãy )?(?:tìm|chỉ|mở|chỉ cho tôi) đường"
                + "(?: (?:đi )?(?:bằng )?" + MODE + "| đi)? từ (.+?) (?:đến|tới) (.+?)"
                + "(?: bằng " + MODE + ")?").matcher(text);
        if (!m.matches() || (m.group(1) != null && m.group(4) != null)) return null;
        String from = m.group(2), to = m.group(3);
        if (to.matches("(?iu).*\\b(bằng|đến|tới|lúc|để)\\b.*") || from.equalsIgnoreCase(to)) return null;
        String mode = m.group(1) != null ? m.group(1) : m.group(4);
        if (mode == null) return null;
        switch (key(mode)) {
            case "xe may": return new Route(from, to, "two-wheeler");
            case "di bo": return new Route(from, to, "walking");
            case "xe dap": return new Route(from, to, "bicycling");
            default: return new Route(from, to, "driving");
        }
    }
}
