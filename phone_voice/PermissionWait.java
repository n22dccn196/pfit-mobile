package vn.e07.voice;

/** Runs on the main thread at each observation, screenshot and action boundary. */
final class PermissionWait {
    enum State { CLEAR, PAUSE, WAIT, RESUME }
    private boolean waiting;

    private int dialogId = -1;

    void reset() { waiting = false; dialogId = -1; }

    boolean shown(String pkg, int windowId) {
        if (!isPermission(pkg)) return false;
        dialogId = windowId;
        return check(pkg) == State.PAUSE;
    }

    static boolean isPermission(String pkg) {
        return pkg.endsWith(".permissioncontroller") || pkg.endsWith(".packageinstaller");
    }

    State focused(int windowId, String pkg) {
        if (waiting && (windowId < 0 || windowId == dialogId))
            return check("");
        return check(pkg);
    }

    State check(String pkg) {
        if (isPermission(pkg)) {
            if (waiting) return State.WAIT;
            waiting = true;
            return State.PAUSE;
        }
        if (!waiting) return State.CLEAR;
        if (pkg.isEmpty()) return State.WAIT;
        reset();
        return State.RESUME;
    }
}
