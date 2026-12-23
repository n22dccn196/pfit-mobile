package vn.e07.voice;

import java.util.*;

/** Main-thread state for one goal. Independent of the rolling model transcript. */
final class TaskProgress {
    private final Map<String,Integer> attempts = new HashMap<>();
    private final Set<String> applied = new HashSet<>();
    private final Map<String,Integer> recent = new HashMap<>();
    private final List<String> verified = new ArrayList<>();
    private boolean stopped;

    void stop() { stopped = true; }

    boolean dispatch(boolean current, String key, String label, java.util.function.BooleanSupplier sink) {
        if (stopped || !current || pending != null) return false;
        if (key != null && !beginWrite(key, label)) return false;
        // A false return or exception does not prove that a write failed.
        return sink.getAsBoolean();
    }
    private String pending, lastWrite = "";
    private int accepted;
    private String lastAction = "";

    private boolean beginWrite(String key, String label) {
        if (pending != null || applied.contains(key) || attempts.getOrDefault(key, 0) >= 2)
            return false;
        pending = key;
        lastWrite = label;
        attempts.put(key, attempts.getOrDefault(key, 0) + 1);
        return true;
    }

    String pending() { return pending; }

    boolean newEvent(Set<Long> before, Set<Long> after) {
        return pending != null && before != null && after != null
                && after.size() == before.size() + 1 && after.containsAll(before);
    }

    void observeWrite(String result) {
        if (pending == null) return;
        if ("applied".equals(result)) {
            applied.add(pending);
            verified.add(lastWrite);
        }
        else if (!"rejected".equals(result)) return;
        pending = null;
    }

    boolean repeated(String state) {
        return recent.merge(state, 1, Integer::sum) >= 3;
    }

    void resetRoute() { recent.clear(); }

    void accepted(String action) {
        accepted++;
        lastAction = action;
    }

    String summary() {
        String summary = "Đã nhận " + accepted + " thao tác";
        if (!lastAction.isEmpty()) summary += " · gần nhất " + lastAction;
        summary += " · đã xác minh " + applied.size() + " lần ghi";
        if (!verified.isEmpty()) summary += " (" + String.join(", ", verified) + ")";
        if (pending != null) summary += " · chưa xác minh " + lastWrite;
        else if (attempts.size() > applied.size()) summary += " · có lần ghi bị từ chối";
        return summary;
    }
}
