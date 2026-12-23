package vn.e07.voice;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashSet;
import java.util.List;

/** Per-task navigation history. Only a return from a different screen closes a cycle. */
final class RouteGuard {
    private final LinkedHashSet<String> departures = new LinkedHashSet<>();
    private String source, pending;

    void observe(String screen) {
        if (source != null && !source.equals(screen)) {
            if (pending != null) departures.add(pending);
            if (departures.size() > 32) departures.remove(departures.iterator().next());
            source = pending = null;
        }
    }

    void accepted(String screen, String operation, String target) {
        if (operation.equals("type") || operation.equals("enter")) {
            reset();
            return;
        }
        source = screen;
        pending = operation.equals("tap")
                ? key(screen, operation, target) : null;
    }

    boolean blocksCycle(String route) { return departures.contains(route); }

    void reset() {
        departures.clear();
        source = pending = null;
    }

    static boolean targetsNode(String op) {
        return op.equals("tap") || op.equals("type") || op.equals("enter");
    }

    static String resolvedTarget(String op, int index, String text,
                                 java.util.function.IntFunction<String> identity) {
        if (targetsNode(op)) return identity.apply(index);
        return op.equals("open") ? text : "";
    }

    static String key(String screen, String operation, String target) {
        return screen + "/" + operation + "/" + target;
    }

    static String screenKey(String packageName, List<String> context) {
        StringBuilder value = new StringBuilder(packageName);
        for (String part : context) value.append('\u0000').append(part == null ? "" : part);
        return digest(value.toString());
    }

    static String targetKey(String viewId, String role, String text, String description,
                            String bounds, String ancestry) {
        return digest(nullToEmpty(viewId) + '\u0000' + nullToEmpty(role) + '\u0000' +
                nullToEmpty(text) + '\u0000' + nullToEmpty(description) + '\u0000' +
                nullToEmpty(bounds) + '\u0000' + nullToEmpty(ancestry));
    }

    private static String nullToEmpty(String value) { return value == null ? "" : value; }

    private static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
