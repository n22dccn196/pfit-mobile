package vn.e07.voice;

import static vn.e07.voice.PermissionWait.State.*;

public class PermissionWaitTest {
    public static void main(String[] args) {
        PermissionWait w = new PermissionWait();
        String maps = AutoPolicy.MAPS, dialog = "com.google.android.permissioncontroller";
        assert w.check("internal.permissioncontrollerdocs") == CLEAR;
        assert w.check("internal.packageinstallerreports") == CLEAR;
        assert w.check("com.google.android.packageinstaller") == PAUSE;
        w.reset();
        // Android may keep returning the old Maps root after the permission event.
        assert !w.shown(maps, 42);
        assert w.shown(dialog, 545);
        assert !w.shown(dialog, 545);
        assert w.focused(545, maps) == WAIT;
        assert w.focused(-1, maps) == WAIT;
        assert w.focused(42, maps) == RESUME;
        assert w.check(maps) == CLEAR;
        assert w.check(dialog) == PAUSE;
        assert w.check(dialog) == WAIT;
        assert w.check("") == WAIT;
        assert w.check(maps) == RESUME;
        assert w.check(maps) == CLEAR;
        assert w.check(dialog) == PAUSE;
        assert w.check(dialog) == WAIT;
        w.reset();
        assert w.check(maps) == CLEAR;
    }
}
