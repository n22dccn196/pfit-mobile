package vn.e07.voice;

public class TaskProgressTest {
    private static int writes;
    private static boolean send(TaskProgress task, String item, boolean current, boolean acknowledged) {
        return task.dispatch(current, item, item, () -> {
            writes++;
            return acknowledged;
        });
    }

    public static void main(String[] args) {
        TaskProgress calendar = new TaskProgress();
        calendar.dispatch(true, "calendar/|họp nhóm", "Họp nhóm", () -> true);
        assert !calendar.newEvent(null, java.util.Collections.singleton(1L));
        assert !calendar.newEvent(java.util.Collections.singleton(1L), java.util.Collections.singleton(1L));
        assert calendar.newEvent(java.util.Collections.singleton(1L), new java.util.HashSet<>(java.util.Arrays.asList(1L, 2L)));
        String a = RouteGuard.screenKey("settings", java.util.Arrays.asList("Connections", "unchecked"));
        String b = RouteGuard.screenKey("settings", java.util.Arrays.asList("SubSettings"));
        String changed = RouteGuard.screenKey("settings", java.util.Arrays.asList("Connections", "checked"));
        String tap = RouteGuard.targetKey("title", "Button", "Network", "", "0 0 50 50", "");
        String other = RouteGuard.targetKey("title", "Button", "Other", "", "0 50 50 100", "");
        RouteGuard guard = new RouteGuard();
        guard.observe(a);
        guard.accepted(a, "tap", tap);
        guard.observe(a);
        assert !guard.blocksCycle(RouteGuard.key(a, "tap", tap)) : "a delayed transition is not a cycle";
        guard.reset();
        guard.observe(a);
        guard.accepted(a, "tap", tap);
        guard.observe(b);
        guard.accepted(b, "back", "");
        guard.observe(a);
        assert guard.blocksCycle(RouteGuard.key(a, "tap", tap));
        assert !guard.blocksCycle(RouteGuard.key(b, "back", "")) : "allow back to escape";
        assert !guard.blocksCycle(RouteGuard.key(a, "tap", other));
        assert !guard.blocksCycle(RouteGuard.key(changed, "tap", tap));
        guard.accepted(a, "tap", other);
        guard.observe(changed);
        guard.accepted(changed, "back", "");
        guard.observe(a);
        assert guard.blocksCycle(RouteGuard.key(a, "tap", tap)) : "alternating routes bypassed guard";
        assert guard.blocksCycle(RouteGuard.key(a, "tap", other));
        guard.reset();
        assert !guard.blocksCycle(RouteGuard.key(a, "tap", tap));
        TaskProgress attempts = new TaskProgress();
        String launch = RouteGuard.key(a, "open", "settings");
        for (int attempt = 1; attempt <= 3; attempt++) {
            guard.observe(a);
            boolean blocked = guard.blocksCycle(launch) || attempts.repeated(launch);
            assert blocked == (attempt == 3) : "unexpected launch block on attempt " + attempt;
            if (blocked) break;
            guard.accepted(a, "open", "settings");
            guard.observe(b);
            guard.accepted(b, "back", "");
        }
        guard.reset();
        TaskProgress navigation = new TaskProgress();
        int[] taps = {0};
        for (int index : new int[]{4, 2, 7}) {
            String screen = index == 2 ? b : a;
            guard.observe(screen);
            String target = RouteGuard.resolvedTarget("tap", index, "", i -> i == 2 ? other : tap);
            if (!guard.blocksCycle(RouteGuard.key(screen, "tap", target)) &&
                    navigation.dispatch(true, null, "", () -> ++taps[0] > 0)) {
                guard.accepted(screen, "tap", target);
            }
        }
        assert taps[0] == 2 : "same resolved control at another index was dispatched again";
        guard.accepted(a, "type", tap);
        assert !guard.blocksCycle(RouteGuard.key(a, "tap", tap));
        TaskProgress task = new TaskProgress();
        assert !send(task, "stale", false, true);
        assert writes == 0;
        assert !send(task, "calendar", true, false);
        for (int i=0; i<40; i++) {
            task.observeWrite("unknown");
            assert !send(task, "calendar", true, true);
        }
        assert writes == 1;
        assert task.summary().contains("chưa xác minh");
        task.observeWrite("applied");
        assert !send(task, "calendar", true, true);
        assert task.summary().contains("calendar");
        assert send(task, "expense/coffee", true, true);
        task.observeWrite("applied");
        assert send(task, "expense/taxi", true, true);
        task.observeWrite("rejected");
        assert send(task, "expense/taxi", true, true);
        task.observeWrite("rejected");
        assert !send(task, "expense/taxi", true, true);
        assert writes == 4;
        for (int i=0; i<20; i++) assert !task.repeated("screen"+(i%10));
        assert task.repeated("screen0");
        task.stop();
        assert !send(task, "late", true, true);
        assert writes == 4;
        assert send(new TaskProgress(), "calendar", true, true);
    }
}
