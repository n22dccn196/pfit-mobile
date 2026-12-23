package vn.e07.voice;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.provider.AlarmClock;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

public final class PhoneService extends AccessibilityService {
    static PhoneService current;
    static final AgentSession session = new AgentSession();

    private void show(AgentSession.Phase phase, CharSequence message) {
        session.publish(generation, steps + 1, phase, message.toString());
    }
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<String> launcherLabels = new ArrayList<>();
    private final Map<String, String> apps = new TreeMap<>();
    private final Set<String> manualConsent = new HashSet<>();
    Assistant assistant;
    int changes;
    int observedChanges(){ return changes; }

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration){
        super.onConfigurationChanged(configuration);
        if(assistant!=null)assistant.rotated();
    }
    private volatile int generation;
    private volatile HttpsURLConnection pending;
    private String goal;
    private String routeTemplate;
    private boolean extractRoute;
    private String eventTitle;
    private Set<Long> previousEvents;

    private Set<Long> eventIds(String title) {
        if (title == null || title.isEmpty()) return null;
        try (android.database.Cursor rows = getContentResolver().query(
                android.provider.CalendarContract.Events.CONTENT_URI,
                new String[]{"_id"}, "title = ? AND deleted = 0", new String[]{title}, null)) {
            if (rows == null) return null;
            Set<Long> ids = new HashSet<>();
            while (rows.moveToNext()) ids.add(rows.getLong(0));
            return ids;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private String agentTask;
    private long agentTurn;
    private int loading, retries, nodeOffset;
    private final PermissionWait permission = new PermissionWait();
    private boolean automatic;
    private long steps;
    private TaskProgress progress = new TaskProgress();
    private final RouteGuard routeGuard = new RouteGuard();
    private String memory = "";
    private boolean reroute;
    private String pausedState;

    // Keep the request bounded independently of the lifetime of the task.
    private void record(JSONObject entry) {
        steps++;
        history.put(entry);
        if (history.length() > 32) history.remove(0);
    }
    private String queryPackage, queryText;
    private int queryWindow;
    private AccessibilityNodeInfo queryNode;
    private void trace(String event) {
        android.util.Log.i("E07Flow", "session=" + generation + " step=" +
            (history == null ? 0 : steps+1) + " " + event);
    }
    private JSONArray history;

    @Override protected void onServiceConnected() {
        current = this;
        if (assistant == null) assistant = new Assistant(this);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (assistant!=null && assistant.human) changes++;
        if (history == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (permission.shown(plain(event.getPackageName()), event.getWindowId()))
            handOverPermission();
    }

    private void handOverPermission() {
        trace("takeover_for_system_permission");
        stop("Cần bạn chọn quyền trên Android · Đã dừng tác vụ · " + progress.summary());
    }
    @Override public void onInterrupt() { stop("Đã ngắt"); }
    @Override public void onDestroy() {
        if (current == this) current = null;
        stop(null);
        if (assistant != null) assistant.close();
        worker.shutdownNow();
        super.onDestroy();
    }

    void cancelTask() {
        if (history != null) stop("Đã dừng · " + progress.summary());
    }

    private void stop(String message) {
        if (assistant != null) assistant.approval = null;
        if (history != null) {
            String reason = message == null ? "reset" : message.startsWith("PFIT ·") ? "done"
                : message;
            trace("end reason=" + (reason.equals("done")?"done":"stopped"));
            session.publish(generation, steps + 1, reason.equals("done")
                    ? AgentSession.Phase.DONE : AgentSession.Phase.STOPPED,
                    message == null ? "Đã ngắt tác vụ" : message);
        }
        loading = retries = nodeOffset = 0;
        permission.reset();
        steps = 0;
        eventTitle = null;
        previousEvents = null;
        progress.stop();
        progress = new TaskProgress();
        routeGuard.reset();
        memory = "";
        reroute = false;
        pausedState = null;
        automatic = false;
        queryPackage = queryText = null;
        queryNode = null;
        generation++;
        HttpsURLConnection previous = pending;
        if (previous != null) new Thread(previous::disconnect).start();
        ui.removeCallbacksAndMessages(null);
        history = null;
        goal = null;
        routeTemplate = null;
        extractRoute = false;
        agentTask = null;
        agentTurn = 0;
        manualConsent.clear();
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    boolean begin(String request, boolean autoEnabled) {
        if (history != null || request.trim().isEmpty()) return false;
        stop(null);
        if (!session.start(generation)) return false;
        automatic = autoEnabled;
        trace("auto=" + autoEnabled);
        goal = request;
        agentTask = java.util.UUID.randomUUID().toString();
        history = new JSONArray();
        apps.clear();
        launcherLabels.clear();
        final int id = generation;
        manualConsent.add(getPackageName());
        CompoundPlan compound = automatic ? CompoundPlan.parse(goal, java.time.LocalDateTime.now()) : null;
        if (compound != null && !locked()) {
            ui.post(() -> executeCompound(id, compound));
            return true;
        }
        AlarmRequest alarm = automatic ? AlarmRequest.parse(goal) : null;
        if (alarm != null && !locked()) {
            ui.post(() -> setAlarm(id, alarm));
            return true;
        }
        worker.execute(() -> {
            Set<String> labels = new LinkedHashSet<>();
            Map<String,String> installed = new TreeMap<>();
            try {
                Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo info : getPackageManager().queryIntentActivities(launcher, 0)) {
                    if (generation != id) return;
                    String pkg = info.activityInfo.packageName;
                    if (!info.activityInfo.exported) continue;
                    String label = info.loadLabel(getPackageManager()).toString();
                    installed.put(pkg, label);
                    labels.add(pkg + " = " + label);
                    addLocalizedLabels(info, labels);
                }
            } catch (RuntimeException failure) {
                ui.post(() -> { if (id == generation) stop("Không lấy được danh sách ứng dụng"); });
                return;
            }
            ui.post(() -> {
                if (id != generation) return;
                apps.putAll(installed);
                launcherLabels.addAll(labels);
                trace("launcher_labels=" + labels.size());
                trace("launcher_packages=" + apps.size());
                if (localLaunch(id)) return;
                LocalPlan.Route route = automatic ? LocalPlan.route(goal) : null;
                if (automatic && route == null && LocalPlan.routeMode(goal) != null) {
                    String saved = getSharedPreferences("plans", 0).getString("route", null);
                    route = LocalPlan.recall(goal, saved);
                    if (route != null) trace("route_template_hit");
                    else extractRoute = true;
                }
                if (route != null && localRoute(id, route)) return;
                if (automatic && !locked()) {
                    GuideCatalog.Result guide = GuideCatalog.select(goal);
                    if (guide != null && guide.missingSlots.isEmpty()) {
                        memory = GuideCatalog.guidance(goal);
                        if ("notes.create".equals(guide.guideId) && openNote(guide.slots.get("text"))) {
                            stop("Đã mở trình ghi chú · Chưa xác minh lưu");
                            return;
                        }
                    }
                }
                next(id);
            });
        });
        return true;
    }

    private void executeCompound(int id, CompoundPlan plan) {
        if (generation != id || locked()) { if (generation == id) stop("Thiết bị đã khóa"); return; }
        if (!plan.isNextOccurrence(java.time.LocalDateTime.now())) {
            // The time-only intent would fire on a different date. No writes yet.
            memory = "Cần đặt đúng ngày " + plan.alarm.toLocalDate()
                    + ". Chưa đặt báo thức hoặc tạo ghi chú.";
            next(id);
            return;
        }
        try {
            startActivity(OfflineCompound.alarm(plan));
            trace("compound_alarm_dispatched");
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            trace("compound_alarm_dispatch_failed");
            finishCompoundNote(id, plan, false);
            return;
        }
        show(AgentSession.Phase.VERIFYING, "Đang kiểm tra báo thức trước khi ghi chú");
        ui.postDelayed(() -> {
            if (generation != id) return;
            android.app.AlarmManager.AlarmClockInfo next =
                    getSystemService(android.app.AlarmManager.class).getNextAlarmClock();
            Calendar at = Calendar.getInstance();
            if (next != null) at.setTimeInMillis(next.getTriggerTime());
            boolean alarmVerified = next != null
                    && at.get(Calendar.YEAR) == plan.alarm.getYear()
                    && at.get(Calendar.DAY_OF_YEAR) == plan.alarm.getDayOfYear()
                    && at.get(Calendar.HOUR_OF_DAY) == plan.alarm.getHour()
                    && at.get(Calendar.MINUTE) == plan.alarm.getMinute();
            trace("compound_alarm_verified=" + alarmVerified);
            finishCompoundNote(id, plan, alarmVerified);
        }, 1600);
    }

    private void finishCompoundNote(int id, CompoundPlan plan, boolean alarmVerified) {
        if (generation != id) return;
        boolean noteOpened = openNote(plan.note);
        trace("compound_note_editor_opened=" + noteOpened);
        String alarm = alarmVerified ? "báo thức đã xác minh" : "báo thức chưa xác minh";
        String noteResult = noteOpened ? "trình ghi chú đã mở, nội dung chưa xác minh lưu" : "không mở được trình ghi chú";
        stop("Kết quả từng phần · " + alarm + " · " + noteResult);
    }

    private boolean openNote(String content) {
        try {
            Intent note = OfflineCompound.note(content);
            if (note.resolveActivity(getPackageManager()) == null) return false;
            startActivity(note);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            trace("note_dispatch_failed");
            return false;
        }
    }

    private boolean localLaunch(int id) {
        if (!automatic || locked()) return false;
        String pkg = LocalPlan.launch(goal, launcherLabels);
        if (pkg == null) return false;
        try {
            execute(id, read(), new JSONObject().put("op", "open").put("text", pkg)
                    .put("localLaunch", true));
            return true;
        } catch (Exception unavailable) {
            return false;
        }
    }

    private boolean localRoute(int id, LocalPlan.Route route) {
        if (!apps.containsKey(AutoPolicy.MAPS) || locked()) return false;
        android.net.Uri uri = android.net.Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1").appendQueryParameter("origin", route.from)
                .appendQueryParameter("destination", route.to)
                .appendQueryParameter("travelmode", route.mode).build();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage(AutoPolicy.MAPS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
        trace("native_route=" + route.mode);
        show(AgentSession.Phase.VERIFYING, "Đang kiểm tra tuyến đường");
        ui.postDelayed(() -> verifyRoute(id, route, 0), 2000);
        return true;
    }

    private void verifyRoute(int id, LocalPlan.Route route, int attempt) {
        if (generation != id) return;
        try {
            Screen screen = read();
            if (AutoPolicy.MAPS.equals(screen.pkg)) {
                String content = LocalPlan.key(screen.context.toString());
                if (content.contains(LocalPlan.key(route.from)) && content.contains(LocalPlan.key(route.to))
                        && content.matches(".*[0-9] *(phut|min|gio|hr).*")
                        && content.matches(".*[0-9] *(km|m)\\b.*")) {
                    trace("route_endpoints_duration_distance_visible");
                    if (routeTemplate != null) {
                        getSharedPreferences("plans", 0).edit().putString("route", routeTemplate).apply();
                        trace("route_template_saved");
                    }
                    stop("PFIT · Đã mở tuyến đường có thời gian và khoảng cách");
                    return;
                }
            }
        } catch (Exception unavailable) {
            trace("route_window_unavailable");
        }
        if (attempt < 3) ui.postDelayed(() -> verifyRoute(id, route, attempt + 1), 1200);
        else next(id);
    }

    private void setAlarm(int id, AlarmRequest alarm) {
        if (id != generation) return;
        if (locked()) { stop("Thiết bị đã khóa"); return; }
        Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, alarm.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, alarm.minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, alarm.label)
                .putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, alarm.days)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean noVibrator = alarm.vibrate &&
                getSystemService(android.os.VibratorManager.class).getVibratorIds().length == 0;
        if (alarm.vibrate) intent.putExtra(AlarmClock.EXTRA_VIBRATE, true);
        try {
            startActivity(intent);
            trace("alarm_intent_dispatched");
            show(AgentSession.Phase.VERIFYING, "Đang kiểm tra giờ báo thức");
            ui.postDelayed(() -> {
                if (generation != id) return;
                android.app.AlarmManager.AlarmClockInfo next =
                        getSystemService(android.app.AlarmManager.class).getNextAlarmClock();
                Calendar time = Calendar.getInstance();
                if (next != null) time.setTimeInMillis(next.getTriggerTime());
                boolean matches = next != null && alarm.days.contains(time.get(Calendar.DAY_OF_WEEK))
                        && time.get(Calendar.HOUR_OF_DAY) == alarm.hour
                        && time.get(Calendar.MINUTE) == alarm.minute;
                trace("next_alarm_matches=" + matches);
                String result = matches ? "Giờ báo thức kế tiếp khớp" : "Đã gửi, chưa xác minh giờ";
                stop((matches && !noVibrator ? "PFIT · " : "") + result
                        + (noVibrator ? " · Máy không có bộ rung" : ""));
                try {
                    startActivity(new Intent(AlarmClock.ACTION_SHOW_ALARMS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException | SecurityException ignored) {
                    trace("alarm_list_unavailable");
                }
            }, 1600);
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            stop("Android không thể mở trình đặt báo thức");
        }
    }

    private void addLocalizedLabels(ResolveInfo info, Set<String> labels) {
        String pkg = info.activityInfo.packageName;
        try {
            android.content.Context app = createPackageContext(pkg, 0);
            int[] ids = {info.labelRes, info.activityInfo.labelRes,
                    info.activityInfo.applicationInfo.labelRes};
            for (String language : new String[]{"vi", "en"}) {
                android.content.res.Configuration config = new android.content.res.Configuration();
                config.setLocale(Locale.forLanguageTag(language));
                android.content.Context localized = app.createConfigurationContext(config);
                for (int resource : ids) {
                    if (resource == 0) continue;
                    try {
                        String name = localized.getString(resource).trim();
                        if (!name.isEmpty()) labels.add(pkg + " = " + name);
                    } catch (android.content.res.Resources.NotFoundException missing) {
                        // The activity may use a label from a separate resource package.
                    }
                }
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException | SecurityException ignored) {
            // Keep the launcher label if this app's localized resources are unavailable.
        }
    }

    private boolean restricted(String pkg) {
        return pkg.equals("com.android.systemui") || PermissionWait.isPermission(pkg);
    }

    private boolean locked() {
        return getSystemService(KeyguardManager.class).isKeyguardLocked()
            || !getSystemService(PowerManager.class).isInteractive();
    }

    private void next(int id) {
        if (generation != id) return;
        show(AgentSession.Phase.OBSERVING, "Bước " + (steps+1) + " · Quan sát");
        ui.postDelayed(() -> observe(id), 1000);
    }

    private void approve(String message, Runnable action) {
        int id = generation;
        trace("approval_requested");
        assistant.approval = () -> {
            if (generation != id) return;
            trace("approved");
            if (!waitForWindow(id)) action.run();
        };
        show(AgentSession.Phase.WAITING, message);
        assistant.open();
    }

    private static String plain(CharSequence value) {
        if (value == null) return "";
        return value.subSequence(0, Math.min(120, value.length())).toString();
    }

    private static class Screen {
        final JSONArray tree = new JSONArray();
        final ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<>();
        // Local only. Include full labels even beyond the transmitted node/text limit.
        final List<String> context = new ArrayList<>();
        final String pkg;
        final int window;
        final int firstWindow, secondWindow;
        static final class Visit {
            final AccessibilityNodeInfo node;
            final int parent;
            Visit(AccessibilityNodeInfo node, int parent) {
                this.node = node;
                this.parent = parent;
            }
        }

        final int offset;
        int visible;
        boolean sameWindow(Screen other) {
            return window == other.window && pkg.equals(other.pkg)
                    && firstWindow == other.firstWindow && secondWindow == other.secondWindow;
        }

        boolean sameContent(Screen other) {
            return sameWindow(other) && context.equals(other.context);
        }

        String state() {
            return pkg + "/" + window + "/" + offset + "/" + context.hashCode();
        }

        String routeState() { return RouteGuard.screenKey(pkg, context); }

        String routeTarget(int index) {
            if (index < 0 || index >= nodes.size()) return "invalid";
            AccessibilityNodeInfo node = nodes.get(index);
            JSONObject row = tree.optJSONObject(index);
            String role = row == null ? "" : row.optString("role");
            String bounds = row == null ? "" : row.optString("bounds");
            StringBuilder ancestry = new StringBuilder();
            int parent = row == null ? -1 : row.optInt("parent", -1);
            int depth = 0;
            while (parent >= 0 && parent < nodes.size() && depth++ < 8) {
                AccessibilityNodeInfo ancestor = nodes.get(parent);
                JSONObject parentRow = tree.optJSONObject(parent);
                ancestry.append(plain(ancestor.getViewIdResourceName())).append('|')
                    .append(parentRow == null ? "" : parentRow.optString("role")).append('|')
                    .append(plain(ancestor.getText()).trim()).append('|')
                    .append(plain(ancestor.getContentDescription()).trim()).append('\u0000');
                parent = parentRow == null ? -1 : parentRow.optInt("parent", -1);
            }
            return RouteGuard.targetKey(plain(node.getViewIdResourceName()), role,
                    plain(node.getText()).trim(), plain(node.getContentDescription()).trim(),
                    bounds, ancestry.toString());
        }

        int scrollTarget(int requested) throws JSONException {
            int[] parents = new int[nodes.size()];
            boolean[] scrolls = new boolean[nodes.size()];
            for (int i = 0; i < nodes.size(); i++) {
                parents[i] = tree.getJSONObject(i).getInt("parent");
                scrolls[i] = nodes.get(i).isScrollable();
            }
            return Pane.scrollTarget(parents, scrolls, requested);
        }

        int nextOffset() {
            int end = offset + nodes.size();
            return visible > end ? end : 0;
        }

        Screen(AccessibilityNodeInfo root, AccessibilityNodeInfo peer, int offset) throws JSONException {
            this.offset = offset;
            pkg = plain(root.getPackageName());
            window = root.getWindowId();
            AccessibilityNodeInfo first = root;
            AccessibilityNodeInfo second = peer;
            if (peer != null && pane(peer).left < pane(root).left) {
                first = peer;
                second = root;
            }
            firstWindow = first.getWindowId();
            secondWindow = second == null ? -1 : second.getWindowId();
            collectTree(first);
            if (second != null) {
                context.add("pane-boundary");
                collectTree(second);
            }
        }

        void collectTree(AccessibilityNodeInfo root) throws JSONException {
            ArrayDeque<Visit> stack = new ArrayDeque<>();
            Set<AccessibilityNodeInfo> seen = new HashSet<>();
            stack.push(new Visit(root, -1));
            while (!stack.isEmpty()) {
                Visit visit = stack.pop();
                AccessibilityNodeInfo n = visit.node;
                if (!seen.add(n)) continue;
                int parent = collect(n, visit.parent);
                for (int i = n.getChildCount() - 1; i >= 0; i--) {
                    AccessibilityNodeInfo child = n.getChild(i);
                    if (child != null) stack.push(new Visit(child, parent));
                }
            }
        }

        int collect(AccessibilityNodeInfo n, int parent) throws JSONException {
            if (n.isEditable()) n.refresh();
            if (n.isPassword() || n.isAccessibilityDataSensitive()) throw new SecurityException();
            if (n.isVisibleToUser()) {
                context.add(String.valueOf(n.getText()));
                context.add(String.valueOf(n.getContentDescription()));
                context.add(n.getViewIdResourceName());
                context.add(n.isChecked() + "/" + n.isSelected() + "/" + n.isEnabled());
            }
            String text = plain(n.getText()), desc = plain(n.getContentDescription());
            if (n.isVisibleToUser() && visible++ >= offset && nodes.size() < 180) {
                Rect rect = new Rect();
                n.getBoundsInScreen(rect);
                JSONObject row = new JSONObject().put("id", nodes.size()).put("parent", parent)
                    .put("role", plain(n.getClassName()).replace("android.widget.", ""))
                    .put("bounds", rect.flattenToString());
                if (secondWindow != -1) row.put("pane", n.getWindowId() == firstWindow ? "left" : "right");
                if (!text.isEmpty()) row.put("text", text);
                if (!desc.isEmpty()) row.put("label", desc);
                if (n.isCheckable()) row.put("checkable", true).put("checked", n.isChecked());
                if (!n.isEnabled()) row.put("enabled", false);
                if (n.isFocused()) row.put("focused", true);
                if (n.isSelected()) row.put("selected", true);
                if (n.isClickable()) row.put("click", true);
                if (n.isEditable()) row.put("edit", true);
                if (n.isScrollable()) row.put("scroll", true);
                tree.put(row);
                parent = nodes.size();
                nodes.add(n);
            }
            return parent;
        }
    }

    private static Pane pane(AccessibilityNodeInfo root) {
        AccessibilityWindowInfo window = root.getWindow();
        if (window == null) throw new IllegalStateException("window changed");
        Rect bounds = new Rect();
        window.getBoundsInScreen(bounds);
        return new Pane(plain(root.getPackageName()), window.getDisplayId(),
                bounds.left, bounds.top, bounds.right, bounds.bottom);
    }

    private AccessibilityNodeInfo adjacentRoot(AccessibilityNodeInfo root) {
        AccessibilityWindowInfo active = root.getWindow();
        if (active == null || active.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) return null;
        Pane current = pane(root);
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getId() == active.getId() || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION)
                continue;
            AccessibilityNodeInfo peer = w.getRoot();
            if (peer != null && current.adjacent(pane(peer))) return peer;
        }
        return null;
    }

    private Screen read() throws JSONException {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (locked() || root == null || restricted(plain(root.getPackageName())))
            throw new SecurityException();
        root.refresh();
        return new Screen(root, adjacentRoot(root), nodeOffset);
    }

    private boolean waitForWindow(int id) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        String pkg = root == null ? "" : plain(root.getPackageName());
        if (locked() || pkg.equals("com.android.systemui")) {
            if(++loading>=6){stop("Cần hỗ trợ · Mở khóa hoặc trở về ứng dụng");return true;}
            show(AgentSession.Phase.WAITING, "Chờ mở khóa hoặc quay lại ứng dụng…");
            ui.postDelayed(() -> observe(id), 1500);
            return true;
        }
        int focused = -1;
        for (AccessibilityWindowInfo window : getWindows()) {
            if (window.isFocused()) { focused = window.getId(); break; }
        }
        if (root != null && focused != root.getWindowId()) pkg = "";
        switch (permission.focused(focused, pkg)) {
            case PAUSE:
                handOverPermission();
                return true;
            case WAIT:
                ui.postDelayed(() -> observe(id), 1000);
                return true;
            case RESUME:
                trace("resume_after_permission");
                ui.postDelayed(() -> observe(id), 600);
                return true;
            default: break;
        }
        if (pkg.isEmpty()) {
            if (++loading >= 15){stop("Cần hỗ trợ · Không xác định được cửa sổ");return true;}
            if (loading == 3) {
                trace("waiting_for_focus");
                show(AgentSession.Phase.WAITING, "Chờ cửa sổ Android · Kiểm tra hộp thoại quyền");
            }
            ui.postDelayed(() -> observe(id), 450);
            return true;
        }
        return false;
    }

    private void retryLater(int id, long initial) {
        retries = Math.min(6, retries + 1);
        ui.postDelayed(() -> observe(id), initial << (retries - 1));
    }

    private void retryObservation(int id, String reason) {
        if (generation != id || waitForWindow(id)) return;
        trace("retry_observation " + reason);
        if (retries >= 2 && !automatic) { stop("Cần hỗ trợ · Không lấy được phản hồi hợp lệ"); return; }
        show(AgentSession.Phase.WAITING, reason.equals("protected") ? "Chờ bạn xử lý màn hình bảo mật…"
                : reason.startsWith("bridge_") ? "Chờ máy chủ · Tự kết nối lại…"
                : "Đang đọc lại giao diện…");
        retryLater(id, 750);
    }

    private void replan(int id, JSONObject command, String reason) {
        if (generation != id) return;
        trace("replan");
        try {
            command.put("result", "not executed: " + reason);
            record(command);
        } catch (JSONException invalid) {
            retryObservation(id, "invalid_command");
            return;
        }
        show(AgentSession.Phase.THINKING, "Đang tìm cách khác · " + reason);
        reroute = true;
        retryLater(id, 1000);
    }

    private void observe(int id) {
        if (generation != id) return;
        try {
            if (waitForWindow(id)) return;
            Screen screen = read();
            loading = 0;
            if (pausedState != null) {
                if (pausedState.equals(screen.state())) {
                    ui.postDelayed(() -> observe(id), 2000);
                    return;
                }
                pausedState = null;
                resetNavigation();
                retries = 0;
            }
            if (progress.pending() != null && screen.pkg.equals("com.samsung.android.calendar")) {
                if (progress.newEvent(previousEvents, eventIds(eventTitle))) {
                    progress.observeWrite("applied");
                    trace("calendar_insert_verified");
                    history.getJSONObject(history.length()-1).put("insertedTitle", eventTitle);
                    previousEvents = null;
                    eventTitle = null;
                }
                if (progress.pending() != null && retries < 2) {
                    retryLater(id, 750);
                    return;
                }
            }
            routeGuard.observe(screen.routeState());
            if (!automatic && !manualConsent.contains(screen.pkg)) {
                approve("Cho gửi ảnh và giao diện của " + screen.pkg + " tới GPU?", () -> {
                    manualConsent.add(screen.pkg);
                    observe(id);
                });
                return;
            }
            if (screen.nodes.isEmpty()) { nodeOffset = 0; retryObservation(id, "empty_tree"); return; }
            JSONObject data = new JSONObject().put("mode","dma").put("continuous",automatic).put("task",agentTask).put("turn",agentTurn).put("goal", goal).put("tree", screen.tree)
                .put("history", history).put("package", screen.pkg)
                .put("memory", memory).put("pending", progress.pending()).put("reroute", reroute)
                .put("offset", screen.offset).put("more", screen.nextOffset() != 0)
                .put("extractRoute", extractRoute).put("apps", new JSONArray(launcherLabels));
            capture(id, screen, data, null);
        } catch (Exception e) {
            trace("unavailable_window " + e.getClass().getSimpleName());
            retryObservation(id, e instanceof SecurityException ? "protected" : "unavailable");
        }
    }

    // Capture only the validated windows, never the whole display or the assistant overlay.
    private void capture(int id, Screen screen, JSONObject data, Bitmap left) {
        int window = left == null ? screen.firstWindow : screen.secondWindow;
        takeScreenshotOfWindow(window, getMainExecutor(), new TakeScreenshotCallback() {
            @Override public void onFailure(int code) {
                if (left != null) left.recycle();
                retryObservation(id, "capture_" + code);
            }
            @Override public void onSuccess(ScreenshotResult shot) {
                try (HardwareBuffer buffer = shot.getHardwareBuffer()) {
                    if (generation != id || waitForWindow(id)) return;
                    if (!read().sameContent(screen)) {
                        retryObservation(id, "window_changed");
                        return;
                    }
                    Bitmap hardware = Bitmap.wrapHardwareBuffer(buffer, shot.getColorSpace());
                    if (hardware == null) { retryObservation(id, "empty_capture"); return; }
                    Bitmap part = hardware.copy(Bitmap.Config.ARGB_8888, false);
                    hardware.recycle();
                    if (left == null && screen.secondWindow != -1) {
                        capture(id, screen, data, part);
                        return;
                    }
                    Bitmap frame;
                    if (left == null) {
                        frame = part;
                    } else {
                        frame = Bitmap.createBitmap(left.getWidth() + part.getWidth(),
                                Math.max(left.getHeight(), part.getHeight()), Bitmap.Config.ARGB_8888);
                        Canvas canvas = new Canvas(frame);
                        canvas.drawBitmap(left, 0, 0, null);
                        canvas.drawBitmap(part, left.getWidth(), 0, null);
                        part.recycle();
                    }
                    show(AgentSession.Phase.THINKING, "Bước " + (steps+1) + " · PFIT");
                    worker.execute(() -> send(id, screen, data, frame));
                } catch (Exception invalid) {
                    retryObservation(id, "protected");
                } finally {
                    if (left != null) left.recycle();
                }
            }
        });
    }

    private void send(int id, Screen screen, JSONObject data, Bitmap frame) {
        HttpsURLConnection c = null;
        try {
            data.put("width", frame.getWidth()).put("height", frame.getHeight());
            double factor = Math.min(1, 960.0 / Math.max(frame.getWidth(), frame.getHeight()));
            Bitmap small = Bitmap.createScaledBitmap(frame, (int)(frame.getWidth()*factor),
                (int)(frame.getHeight()*factor), true);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 80, bytes);
            small.recycle();
            data.put("image", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP));
            if (generation != id) return;
            c = (HttpsURLConnection)new URL(new URL(Config.URL), "/step").openConnection();
            pending = c;
            if (generation != id) return;
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5000);
            c.setReadTimeout(55000);
            c.setDoOutput(true);
            c.setRequestProperty("Authorization", "Bearer " + Config.TOKEN);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = c.getOutputStream()) {
                out.write(data.toString().getBytes("UTF-8"));
            }
            if (c.getResponseCode() != 200) throw new IOException();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))) {
                JSONObject command = new JSONObject(in.readLine());
                ui.post(() -> decide(id, screen, command));
            }
        } catch (Exception e) {
            ui.post(() -> { if (generation == id) stop("Mất kết nối DMA · Đã dừng"); });
        } finally {
            pending = null;
            frame.recycle();
            if (c != null) c.disconnect();
        }
    }

    private static boolean mapsSearch(AccessibilityNodeInfo field) {
        return field.isEditable() &&
            (AutoPolicy.MAPS + ":id/search_omnibox_edit_text").equals(field.getViewIdResourceName());
    }

    private void resetNavigation() {
        progress.resetRoute();
        routeGuard.reset();
    }

    private void waitForChange(int id, Screen screen, String message) {
        pausedState = screen.state();
        stop("Cần hỗ trợ · "+message);
    }

    private void decide(int id, Screen screen, JSONObject command) {
        if (id != generation) return;
        if (!"dma".equals(command.optString("mode")) ||
                !agentTask.equals(command.optString("task")) || agentTurn != command.optLong("turn",-1)) {
            stop("Phản hồi không khớp phiên DMA");
            return;
        }
        agentTurn++;
        if ("observe".equals(command.optString("op"))) {
            ui.postDelayed(() -> observe(id), 300);
            return;
        }
        String op = command.optString("op");
        String text = command.optString("text");
        int target = command.optInt("target",-1);
        trace("decision=" + op);
        if (waitForWindow(id)) return;
        if (progress.pending() != null) {
            stop("Cần kiểm tra kết quả ghi · Đã dừng để tránh ghi lặp");
            return;
        }
        String facts = command.optString("memory");
        if (!facts.isEmpty()) memory = facts;
        command.remove("memory");
        Runnable run = () -> execute(id, screen, command);
        switch (op) {
            case "route":
                if (automatic && extractRoute) {
                    extractRoute = false;
                    String origin = command.optString("origin"), dest = command.optString("destination");
                    String mode = LocalPlan.routeMode(goal);
                    routeTemplate = LocalPlan.template(goal, origin, dest);
                    if (mode != null && routeTemplate != null &&
                            localRoute(id, new LocalPlan.Route(origin, dest, mode))) return;
                }
                next(id);
                return;
            case "approve":
                String warning = "sensitive".equals(command.optString("reason"))
                        ? "Thao tác nhạy cảm" : "DMA chưa chắc chắn";
                Runnable confirm = () -> {
                    if (generation != id) return;
                    try {
                        if (!read().sameContent(screen)) {
                            stop("Giao diện đã đổi · Hủy duyệt");
                            return;
                        }
                        record(command.put("result","approved"));
                        next(id);
                    } catch (Exception e) {
                        stop("Không xác minh được màn hình · Hủy duyệt");
                    }
                };
                if (AutoPolicy.autoApprove(automatic, command.optString("reason"))) {
                    trace("auto_approved");
                    confirm.run();
                } else {
                    approve(warning + " · " + text, confirm);
                }
                return;
            case "blocked":
                if(command.optBoolean("needsHuman")){
                    stop("Cần hỗ trợ · "+text);
                    return;
                }
                if (progress.repeated(screen.state() + "/blocked") && reroute) {
                    waitForChange(id, screen, "Chờ thay đổi màn hình · " + text);
                    return;
                }
                nodeOffset = screen.nextOffset();
                replan(id, command, text);
                return;
            case "open":
                if (!apps.containsKey(text)) { replan(id, command, "Không tìm thấy ứng dụng"); return; }
                if (automatic || manualConsent.contains(text)) { run.run(); return; }
                approve("Mở và chia sẻ giao diện " + apps.get(text) + " (" + text + ")?", run);
                return;
            case "tap": case "type": case "enter":
                if (target < 0 || target >= screen.nodes.size()) { replan(id, command, "Sai phần tử"); return; }
                if (automatic && op.equals("tap") && AutoPolicy.VIDEO.equals(screen.pkg)) {
                    AccessibilityNodeInfo button = screen.nodes.get(target);
                    while (button != null && !button.isClickable()) button = button.getParent();
                    if (button != null && (AutoPolicy.VIDEO + ":id/skip_ad_button").equals(button.getViewIdResourceName())) {
                        int parent = screen.nodes.indexOf(button);
                        if (parent >= 0) {
                            try { command.put("target", parent); }
                            catch (JSONException invalid) { replan(id, command, "Sai nút bỏ qua"); return; }
                            run.run();
                            return;
                        }
                    }
                }
                if (automatic && screen.pkg.equals(AutoPolicy.MAPS) &&
                        (op.equals("type") || (op.equals("enter") && screen.pkg.equals(queryPackage)))) {
                    for (int i = 0; i < screen.nodes.size(); i++) {
                        AccessibilityNodeInfo field = screen.nodes.get(i);
                        if (!mapsSearch(field)) continue;
                        if (op.equals("enter") && !field.isFocused()) continue;
                        try { command.put("target", i); }
                        catch (JSONException invalid) { replan(id, command, "Sai ô tìm kiếm"); return; }
                        run.run();
                        return;
                    }
                }
                if (automatic && op.equals("enter") && screen.pkg.equals(AutoPolicy.MAPS) &&
                        screen.pkg.equals(queryPackage) && screen.nodes.get(target).isEditable() &&
                        plain(screen.nodes.get(target).getText()).equals("Tìm kiếm ở đây")) {
                    run.run();
                    return;
                }
                if (automatic && op.equals("enter") && screen.pkg.equals(queryPackage)
                        && screen.window == queryWindow && queryText != null) {
                    for (int i = 0; i < screen.nodes.size(); i++) {
                        AccessibilityNodeInfo field = screen.nodes.get(i);
                        if (field.isEditable() && field.isFocused()
                                && queryText.equals(plain(field.getText()))) {
                            try { command.put("target", i); }
                            catch (JSONException invalid) { replan(id, command, "Sai mục tìm kiếm"); return; }
                            run.run();
                            return;
                        }
                    }
                    if (AutoPolicy.MAPS.equals(screen.pkg)) {
                        for (int i = 0; i < screen.nodes.size(); i++) {
                            AccessibilityNodeInfo result = screen.nodes.get(i);
                            String title = plain(result.getText()) + " " + plain(result.getContentDescription());
                            if (result.isClickable() && queryText.length() >= 5 &&
                                    title.trim().toLowerCase(Locale.ROOT).startsWith(queryText.toLowerCase(Locale.ROOT))) {
                                try { command.put("op", "tap").put("target", i); }
                                catch (JSONException invalid) { replan(id, command, "Sai kết quả"); return; }
                                run.run();
                                return;
                            }
                        }
                    }
                }
                // Continuous execution applies to every app. The branches above
                // only resolve a better target for specific controls.
                if (automatic) { run.run(); return; }
                JSONObject node = screen.tree.optJSONObject(target);
                String name = node.optString("label", node.optString("text",""));
                if (name.isEmpty()) name = node.optString("role") + " · " + node.optString("bounds");
                AccessibilityNodeInfo n = screen.nodes.get(target);
                boolean submittedSearch = screen.pkg.equals(queryPackage) && screen.window == queryWindow
                    && n.equals(queryNode) && n.isFocused() && queryText != null && queryText.contentEquals(n.getText() == null ? "" : n.getText());
                if (op.equals("type") && n.isEditable()) name += " " + plain(n.getHintText());
                if (AutoPolicy.automatic(screen.pkg, op, name, plain(n.getViewIdResourceName()),
                        n.isEditable(), n.isCheckable(), submittedSearch)) {
                    run.run();
                    return;
                }
                String prompt = op.equals("tap") ? "Chạm " + name :
                    op.equals("enter") ? "Gửi nội dung ô " + name : "Nhập “" + text + "” vào " + name;
                approve(prompt + "?", run);
                return;
            case "back":
                if (automatic)
                    run.run();
                else approve("Quay lại?", run);
                return;
            case "wait": case "done": case "scroll_up": case "scroll_down": run.run(); return;
            default: replan(id, command, "Lệnh chưa được hỗ trợ");
        }
    }

    private boolean nodeAction(AccessibilityNodeInfo node, int action, String text) {
        if (!node.isEnabled() || node.isPassword()) return false;
        if (action == AccessibilityNodeInfo.ACTION_SET_TEXT) {
            if (!node.isEditable() || text.isEmpty()) return false;
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            return node.performAction(action, args);
        }
        if (action == AccessibilityNodeInfo.ACTION_CLICK && !node.isClickable()) return false;
        return node.performAction(action);
    }

    private void execute(int id, Screen old, JSONObject cmd) {
        if (generation != id) return;
        try {
            if (waitForWindow(id)) return;
            Screen now = read();
            if (!now.sameWindow(old)) {
                replan(id, cmd, "window_changed"); return;
            }
            String op = cmd.getString("op"), text = cmd.optString("text");
            int index = cmd.optInt("target",-1);
            boolean targetAction = RouteGuard.targetsNode(op);
            if (targetAction && (index < 0 || index >= old.nodes.size())) {
                replan(id, cmd, "Sai phần tử");
                return;
            }
            if (targetAction && (index >= now.nodes.size() ||
                    !now.tree.getJSONObject(index).toString().equals(old.tree.getJSONObject(index).toString())
                    || !now.nodes.get(index).equals(old.nodes.get(index)))) {
                replan(id, cmd, "target_changed");
                return;
            }
            boolean sameSearch = targetAction && automatic && AutoPolicy.MAPS.equals(now.pkg)
                && (op.equals("type") || op.equals("enter")) && index < now.nodes.size()
                && mapsSearch(old.nodes.get(index)) && mapsSearch(now.nodes.get(index));
            if (targetAction && !sameSearch && !now.context.equals(old.context)) {
                trace("stale_context");
                show(AgentSession.Phase.OBSERVING, "Nội dung đã đổi · Kiểm tra lại");
                record(cmd.put("result", "cancelled: screen changed before action"));
                next(id);
                return;
            }
            if (targetAction) cmd.put("element", now.tree.getJSONObject(index));
            String targetIdentity = RouteGuard.resolvedTarget(op, index, text, old::routeTarget);
            boolean splitScroll = old.secondWindow != -1 &&
                    (op.equals("scroll_down") || op.equals("scroll_up"));
            if (splitScroll) {
                index = old.scrollTarget(index);
                if (index < 0) { replan(id, cmd, "Không có danh sách để cuộn"); return; }
                if (!now.sameContent(old) || now.scrollTarget(cmd.optInt("target", -1)) != index ||
                        !now.nodes.get(index).equals(old.nodes.get(index))) {
                    replan(id, cmd, "scroll_changed");
                    return;
                }
                cmd.put("target", index);
                targetIdentity = old.routeTarget(index);
            }
            String state = old.routeState();
            String route = RouteGuard.key(state, op, targetIdentity);
            boolean cycle = routeGuard.blocksCycle(route);
            String attempt = op.equals("open") ? route : RouteGuard.key(old.state(), op, targetIdentity);
            if (!op.equals("done") && (cycle || progress.repeated(attempt))) {
                if (reroute) {
                    waitForChange(id, old, "Chờ thay đổi màn hình · thao tác lặp đã bị bỏ qua");
                    return;
                }
                replan(id, cmd, cycle ? "Đã quay lại màn hình cũ. Hãy chọn mục khác." : "Thử cách khác");
                return;
            }
            reroute = false;
            if (!op.equals("done") && !op.equals("wait"))
                show(AgentSession.Phase.EXECUTING, "Bước " + (steps+1) + " · Thực thi");
            boolean ok = false;
            switch (op) {
                case "done":
                    if (!now.context.equals(old.context)) {
                        stop("Màn hình đã thay đổi · Cần kiểm tra kết quả");
                        return;
                    }
                    stop("PFIT · " + text);
                    return;
                case "open":
                    Intent launch = getPackageManager().getLaunchIntentForPackage(text);
                    if (launch != null && apps.containsKey(text)) {
                        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        if (!automatic) manualConsent.add(text);
                        ok = true;
                    }
                    break;
                case "back": ok = performGlobalAction(GLOBAL_ACTION_BACK); break;
                case "wait": ok = true; break;
                case "scroll_down": case "scroll_up":
                    List<AccessibilityNodeInfo> candidates = splitScroll
                            ? Collections.singletonList(now.nodes.get(index)) : now.nodes;
                    for (AccessibilityNodeInfo n : candidates) {
                        if (n.isScrollable() && n.performAction(op.equals("scroll_down") ?
                                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD :
                                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                            ok = true;
                            break;
                        }
                    }
                    break;
                case "tap": case "type": case "enter":
                    int action = op.equals("tap") ? AccessibilityNodeInfo.ACTION_CLICK :
                        op.equals("type") ? AccessibilityNodeInfo.ACTION_SET_TEXT :
                        AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId();
                    AccessibilityNodeInfo n = now.nodes.get(index);
                    String name = plain(n.getText()).trim();
                    if (name.isEmpty()) name = plain(n.getContentDescription()).trim();
                    boolean commit = cmd.optBoolean("write") || (op.equals("tap") &&
                        name.matches("(?iu)(lưu|save|gửi|send|submit|xác nhận|confirm|tạo|create|đặt hàng|place order)"));
                    String entity = cmd.optString("record").trim();
                    if (entity.isEmpty()) {
                        StringBuilder fields = new StringBuilder();
                        for (AccessibilityNodeInfo field : now.nodes) {
                            if (field.isEditable()) fields.append('|').append(plain(field.getText()));
                        }
                        entity = fields.length() == 0 ? (name.isEmpty() ? op : name) : fields.toString();
                    }
                    String key = commit ? now.pkg + "/" + entity.toLowerCase(Locale.ROOT) : null;
                    if (commit && now.pkg.equals("com.samsung.android.calendar")) {
                        eventTitle = null;
                        for (AccessibilityNodeInfo field : now.nodes) {
                            if (field.isEditable() && "com.samsung.android.calendar:id/title".equals(
                                    field.getViewIdResourceName())) eventTitle = plain(field.getText()).trim();
                        }
                        previousEvents = eventIds(eventTitle);
                    }
                    ok = progress.dispatch(id == generation && now.sameWindow(old), key, entity,
                            () -> nodeAction(n, action, text));
                    if (commit && !ok && progress.pending() == null) {
                        replan(id, cmd, "Kiểm tra lại kết quả đã ghi");
                        return;
                    }
                    if (ok && op.equals("type") &&
                            (AutoPolicy.MAPS.equals(now.pkg) || AutoPolicy.VIDEO.equals(now.pkg))) {
                        queryPackage = now.pkg;
                        queryWindow = now.window;
                        queryNode = n;
                        queryText = text;
                    } else queryPackage = null;
                    break;
                default: replan(id, cmd, "Lệnh không hợp lệ"); return;
            }
            boolean accepted = ok && !op.equals("wait");
            nodeOffset = accepted || progress.pending() != null ? 0 : now.nextOffset();
            if (accepted) {
                retries = 0;
                progress.accepted(op);
                if (progress.pending() == null) routeGuard.accepted(state, op, targetIdentity);
            }
            trace("executed=" + op + " accepted=" + ok);
            if (accepted && op.equals("open") && cmd.optBoolean("localLaunch")
                    && text.equals(LocalPlan.launch(goal, launcherLabels))) {
                trace("native_launch");
                ui.postDelayed(() -> {
                    if (generation != id) return;
                    AccessibilityNodeInfo root = getRootInActiveWindow();
                    if (root != null && text.equals(plain(root.getPackageName()))) {
                        stop("PFIT · Đã mở " + apps.get(text));
                    } else next(id);
                }, 1400);
                return;
            }
            cmd.put("result", ok ? "accepted" : "failed");
            record(cmd);
            if (!accepted) {
                retryLater(id, 1000);
            } else {
                next(id);
            }
        } catch (Exception error) {
            if (generation == id && !waitForWindow(id)) {
                trace("execute_failed " + error.getClass().getSimpleName());
                try {
                    record(cmd.put("result", "outcome unknown; verify before another write"));
                } catch (JSONException ignored) {}
                retryObservation(id, "execution_unknown");
            }
        }
    }
}
