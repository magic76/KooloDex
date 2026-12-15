package com.crewpocket.helper;

import android.content.Context;
import android.media.AudioManager;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Clean, zero-legacy-policy direct executor for Gemini 4 Live (Plan A).
 *
 * Design principles:
 * 1. Only 3 tools: quick_action, screen_action, see_screen.
 * 2. Every screen_action / see_screen automatically sends a Set-of-Mark (#1..#20)
 *    annotated JPEG screenshot + compact element list + audioPlaying state.
 * 3. Atomic "search" action collapses tap-search + type + commit_search + inspect
 *    into a single reliable step.
 * 4. Zero goal-guessing, zero premature ANSWER_READY stops, zero semantic_v2
 *    AMBIGUOUS rejections, zero speech muting.
 */
final class DirectLiveAgentExecutor {
    private static final String TAG = "CrewDirectAgent";
    private static final int MAX_SOM_ELEMENTS = 40;
    private static final int MAX_TRACE_ENTRIES = 24;

    private static final Object TRACE_LOCK = new Object();
    private static final Deque<String> RECENT_TRACES = new ArrayDeque<>();
    private static int totalCalls = 0;
    private static int totalOk = 0;
    private static long totalDurationMs = 0L;

    static void clearTrace() {
        synchronized (TRACE_LOCK) {
            RECENT_TRACES.clear();
            totalCalls = 0;
            totalOk = 0;
            totalDurationMs = 0L;
        }
    }

    static String buildReport() {
        synchronized (TRACE_LOCK) {
            StringBuilder out = new StringBuilder();
            out.append("Direct Agent (Plan A · Gemini 4 Live)\n");
            if (totalCalls == 0) {
                out.append("No direct tool calls in this process yet.");
                return out.toString();
            }
            long avgMs = totalDurationMs / Math.max(1, totalCalls);
            int pct = (totalOk * 100) / Math.max(1, totalCalls);
            out.append("Calls: ").append(totalCalls)
                    .append(" · OK: ").append(totalOk).append(" (").append(pct).append("%)")
                    .append(" · Avg: ").append(avgMs).append(" ms\n\n")
                    .append("Recent actions (latest ").append(RECENT_TRACES.size()).append("):\n");
            for (String line : RECENT_TRACES) {
                out.append(line).append('\n');
            }
            return out.toString().trim();
        }
    }

    private static void recordTrace(
            String toolName,
            JSONObject args,
            JSONObject result,
            long elapsedMs) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        String sub = "";
        if ("quick_action".equals(toolName)) {
            sub = args.optString("kind", "");
        } else if ("screen_action".equals(toolName)) {
            sub = args.optString("action", "");
            int id = args.optInt("id", -1);
            if (id > 0) sub += " #" + id;
        }
        boolean ok = result != null && result.optBoolean("ok", false);
        boolean audio = result != null && result.optBoolean("audioPlaying", false);
        String app = result == null ? "" : result.optString("app", "");
        String note = result == null ? "" : result.optString("note", "");
        StringBuilder line = new StringBuilder();
        line.append(time).append("  ")
                .append(toolName);
        if (!sub.isEmpty()) line.append("(").append(sub).append(")");
        line.append(" · ").append(ok ? "OK" : "FAIL")
                .append(" · ").append(elapsedMs).append("ms");
        if (!app.isEmpty()) {
            int dot = app.lastIndexOf('.');
            line.append(" · ").append(dot >= 0 ? app.substring(dot + 1) : app);
        }
        if (audio) line.append(" · ♫");
        if (!ok && !note.isEmpty()) {
            line.append(" · ").append(truncate(note, 40));
        }
        synchronized (TRACE_LOCK) {
            totalCalls++;
            if (ok) totalOk++;
            totalDurationMs += Math.max(0L, elapsedMs);
            if (RECENT_TRACES.size() >= MAX_TRACE_ENTRIES) {
                RECENT_TRACES.removeFirst();
            }
            RECENT_TRACES.addLast(line.toString());
        }
    }

    interface StatusCallback {
        void onStatus(String message);
    }

    static final class SomElement {
        final int index;
        final String label;
        final String role;
        final int left;
        final int top;
        final int right;
        final int bottom;
        final boolean editable;
        final boolean clickable;

        SomElement(int index, String label, String role,
                   int left, int top, int right, int bottom,
                   boolean editable, boolean clickable) {
            this.index = index;
            this.label = label;
            this.role = role;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.editable = editable;
            this.clickable = clickable;
        }

        int centerX() {
            return (left + right) / 2;
        }

        int centerY() {
            return (top + bottom) / 2;
        }
    }

    private final Context appContext;
    private final PhoneRuntimeExecutor runtime;
    private final LiveVisionController vision;
    private final StatusCallback statusCallback;

    private final Object snapshotLock = new Object();
    private List<SomElement> lastElements = new ArrayList<>();
    private int lastScreenWidth = 1080;
    private int lastScreenHeight = 2400;
    private String lastPackage = "";

    DirectLiveAgentExecutor(
            Context appContext,
            PhoneRuntimeExecutor runtime,
            LiveVisionController vision,
            StatusCallback statusCallback) {
        this.appContext = appContext != null ? appContext.getApplicationContext() : null;
        this.runtime = runtime;
        this.vision = vision;
        this.statusCallback = statusCallback;
    }

    static boolean handlesTool(String toolName) {
        return "quick_action".equals(toolName)
                || "screen_action".equals(toolName)
                || "see_screen".equals(toolName);
    }

    JSONObject execute(String toolName, JSONObject args) {
        JSONObject safeArgs = args != null ? args : new JSONObject();
        long start = System.currentTimeMillis();
        JSONObject res;
        try {
            if ("quick_action".equals(toolName)) {
                res = executeQuickAction(safeArgs);
            } else if ("see_screen".equals(toolName)) {
                notifyStatus("正在看畫面…");
                res = captureAndAnnotate(true, "screen_captured");
            } else if ("screen_action".equals(toolName)) {
                res = executeScreenAction(safeArgs);
            } else {
                res = errorJson("Unsupported tool: " + toolName);
            }
        } catch (java.net.ConnectException ce) {
            Log.w(TAG, "Accessibility bridge offline (127.0.0.1:8766) for " + toolName);
            res = errorJson("ACCESSIBILITY_OFF: 螢幕操作（無障礙服務）未開啟或剛重啟，請提醒使用者到 Crew Helper 首頁重新開啟「螢幕操作」。");
        } catch (Exception e) {
            Log.w(TAG, "Direct tool failed: " + toolName, e);
            res = errorJson(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
        recordTrace(toolName, safeArgs, res, System.currentTimeMillis() - start);
        return res;
    }

    private JSONObject executeQuickAction(JSONObject args) throws Exception {
        notifyStatus("正在快速執行…");
        JSONObject res = new QuickIntentRouter(appContext).execute(args);
        boolean ok = res.optBoolean("success", false);
        boolean fallback = res.optBoolean("fallbackToUi", false);
        JSONObject out = new JSONObject()
                .put("ok", ok)
                .put("fallbackToUi", fallback)
                .put("audioPlaying", isAudioPlaying())
                .put("message", res.optString("message", ok ? "done" : "failed"));
        if (!res.optString("package", "").isEmpty()) {
            out.put("app", res.optString("package", ""));
        }
        return out;
    }

    private JSONObject executeScreenAction(JSONObject args) throws Exception {
        String action = args.optString("action", "").trim().toLowerCase(Locale.ROOT);
        if (action.isEmpty()) {
            return errorJson("Missing action");
        }
        switch (action) {
            case "open_app":
                return doOpenApp(args);
            case "search":
                return doAtomicSearch(args);
            case "tap":
                return doTap(args);
            case "type":
                return doType(args);
            case "scroll":
                return doScroll(args);
            case "back":
                notifyStatus("正在返回…");
                runtime.post("/key", new JSONObject().put("key", "back"));
                sleepQuietly(550);
                return captureAndAnnotate(true, "pressed_back");
            case "home":
                notifyStatus("正在回主畫面…");
                runtime.post("/key", new JSONObject().put("key", "home"));
                sleepQuietly(550);
                return captureAndAnnotate(true, "pressed_home");
            default:
                return errorJson("Unknown screen_action: " + action);
        }
    }

    private JSONObject doOpenApp(JSONObject args) throws Exception {
        String target = args.optString("target", "").trim();
        if (target.isEmpty()) {
            target = args.optString("text", "").trim();
        }
        if (target.isEmpty()) {
            return errorJson("open_app requires target app name");
        }
        notifyStatus("正在開啟 " + target + "…");
        String knownPkg = AppLaunchTargetPolicy.knownPackageForOpenTarget(target);
        JSONObject payload = new JSONObject();
        if (knownPkg != null && !knownPkg.isEmpty()) {
            payload.put("package", knownPkg);
        } else {
            payload.put("app", target);
        }
        JSONObject reply = runtime.post("/launch", payload);
        if (!reply.optBoolean("success", false) && knownPkg != null && !knownPkg.isEmpty()) {
            reply = runtime.post("/launch", new JSONObject().put("app", target));
        }
        if (!reply.optBoolean("success", false)) {
            return errorJson(reply.optString("error", "Failed to open app: " + target));
        }
        sleepQuietly(950);
        return captureAndAnnotate(true, "opened_" + target);
    }

    /**
     * Atomic 1-step search: locate/open search bar if collapsed, type query,
     * commit search, wait for results, and return annotated Set-of-Mark screen.
     */
    private JSONObject doAtomicSearch(JSONObject args) throws Exception {
        String query = args.optString("text", "").trim();
        if (query.isEmpty()) {
            query = args.optString("target", "").trim();
        }
        if (query.isEmpty()) {
            return errorJson("search requires text");
        }
        notifyStatus("正在搜尋「" + query + "」…");

        // Step 1: scan ALL raw nodes (never capped at 20!) for an editable field or Search trigger.
        JSONObject nodesResp = runtime.get("/nodes");
        int[] editCenter = findRawEditableCenter(nodesResp);
        if (editCenter == null) {
            int[] searchBtn = findRawSearchTriggerCenter(nodesResp);
            if (searchBtn != null) {
                Log.i(TAG, "doAtomicSearch: tapping search trigger at " + searchBtn[0] + "," + searchBtn[1]);
                runtime.post("/tap", new JSONObject().put("x", searchBtn[0]).put("y", searchBtn[1]));
                sleepQuietly(550);
                nodesResp = runtime.get("/nodes");
                editCenter = findRawEditableCenter(nodesResp);
                if (editCenter == null) {
                    // Apps like Apple Music have a Search tab first, then a collapsed search bar at the top.
                    int[] innerBar = findRawTopSearchBarCenter(nodesResp);
                    if (innerBar != null) {
                        Log.i(TAG, "doAtomicSearch: tapping inner search bar at " + innerBar[0] + "," + innerBar[1]);
                        runtime.post("/tap", new JSONObject().put("x", innerBar[0]).put("y", innerBar[1]));
                        sleepQuietly(450);
                        nodesResp = runtime.get("/nodes");
                        editCenter = findRawEditableCenter(nodesResp);
                    }
                }
            }
        }
        if (editCenter != null) {
            Log.i(TAG, "doAtomicSearch: focusing edit box at " + editCenter[0] + "," + editCenter[1]);
            runtime.post("/tap", new JSONObject().put("x", editCenter[0]).put("y", editCenter[1]));
            sleepQuietly(300);
        }

        // Step 2: type query
        JSONObject typeResp = runtime.post("/type", new JSONObject().put("text", query));
        Log.i(TAG, "doAtomicSearch: /type ok=" + typeResp.optBoolean("success", false)
                + " err=" + typeResp.optString("error", ""));
        if (!typeResp.optBoolean("success", false)) {
            return captureAndAnnotate(false,
                    "SEARCH_FAILED: could not type into search box ("
                            + typeResp.optString("error", "no_editable_field")
                            + "). Look at the screenshot and tap the search bar manually first.");
        }
        sleepQuietly(300);

        // Step 3: commit search
        JSONObject commitResp = runtime.post("/commit_search", new JSONObject());
        Log.i(TAG, "doAtomicSearch: /commit_search ok=" + commitResp.optBoolean("success", false));
        sleepQuietly(1050);

        // Step 4: capture fresh Set-of-Mark screenshot of results
        boolean commitOk = commitResp.optBoolean("success", false);
        return captureAndAnnotate(commitOk,
                commitOk ? ("searched_" + query) : ("typed_but_commit_unconfirmed_" + query));
    }

    private JSONObject doTap(JSONObject args) throws Exception {
        int id = args.optInt("id", -1);
        String target = args.optString("target", "").trim();
        boolean hasXY = args.has("x") && args.has("y");

        List<SomElement> snapshot;
        int sw;
        int sh;
        synchronized (snapshotLock) {
            snapshot = new ArrayList<>(lastElements);
            sw = lastScreenWidth;
            sh = lastScreenHeight;
        }

        int tapX = -1;
        int tapY = -1;
        String tappedLabel = "";

        if (id >= 1 && id <= snapshot.size()) {
            SomElement el = snapshot.get(id - 1);
            tapX = el.centerX();
            tapY = el.centerY();
            tappedLabel = "#" + id + " " + el.label;
        } else if (hasXY) {
            double nx = args.optDouble("x", -1);
            double ny = args.optDouble("y", -1);
            if (nx >= 0 && nx <= 1000 && ny >= 0 && ny <= 1000) {
                tapX = (int) Math.round((nx / 1000.0) * sw);
                tapY = (int) Math.round((ny / 1000.0) * sh);
                tappedLabel = "(" + (int) nx + "," + (int) ny + ")";
            }
        } else if (!target.isEmpty()) {
            SomElement matched = findByLabel(snapshot, target);
            if (matched != null) {
                tapX = matched.centerX();
                tapY = matched.centerY();
                tappedLabel = matched.label;
            } else {
                // Scan ALL raw /nodes (uncapped!) so items beyond MAX_SOM_ELEMENTS can always be tapped by label.
                JSONObject fresh = runtime.get("/nodes");
                int[] rawCenter = findRawLabelCenter(fresh, target);
                if (rawCenter != null) {
                    tapX = rawCenter[0];
                    tapY = rawCenter[1];
                    tappedLabel = target;
                }
            }
        }

        if (tapX < 0 || tapY < 0) {
            return captureAndAnnotate(false,
                    "Target not found on screen (id=" + id + ", target=" + target + "). Pick a visible #id or x,y.");
        }

        notifyStatus(tappedLabel.isEmpty() ? "正在點擊…" : "正在點擊 " + truncate(tappedLabel, 14) + "…");
        JSONObject reply = runtime.post("/tap", new JSONObject().put("x", tapX).put("y", tapY));
        if (!reply.optBoolean("success", false)) {
            return captureAndAnnotate(false, "Tap failed: " + reply.optString("error", "unknown"));
        }
        sleepQuietly(750);
        return captureAndAnnotate(true, "tapped_" + tappedLabel);
    }

    private JSONObject doType(JSONObject args) throws Exception {
        String text = args.optString("text", "");
        boolean submit = args.optBoolean("submit", false);
        if (text.isEmpty()) {
            return errorJson("type requires text");
        }
        notifyStatus("正在輸入文字…");
        JSONObject reply = runtime.post("/type", new JSONObject().put("text", text));
        if (!reply.optBoolean("success", false)) {
            return captureAndAnnotate(false, "Type failed: " + reply.optString("error", "no_editable_field"));
        }
        if (submit) {
            sleepQuietly(250);
            runtime.post("/commit_search", new JSONObject());
            sleepQuietly(850);
        } else {
            sleepQuietly(450);
        }
        return captureAndAnnotate(true, submit ? "typed_and_submitted" : "typed");
    }

    private JSONObject doScroll(JSONObject args) throws Exception {
        String dir = args.optString("direction", "down").trim().toLowerCase(Locale.ROOT);
        int sw;
        int sh;
        synchronized (snapshotLock) {
            sw = lastScreenWidth;
            sh = lastScreenHeight;
        }
        int cx = sw / 2;
        int cy = sh / 2;
        int x1 = cx, y1 = cy, x2 = cx, y2 = cy;
        if ("down".equals(dir) || "forward".equals(dir)) {
            y1 = (int) (sh * 0.72);
            y2 = (int) (sh * 0.28);
        } else if ("up".equals(dir) || "backward".equals(dir)) {
            y1 = (int) (sh * 0.30);
            y2 = (int) (sh * 0.74);
        } else if ("right".equals(dir)) {
            x1 = (int) (sw * 0.80);
            x2 = (int) (sw * 0.20);
        } else if ("left".equals(dir)) {
            x1 = (int) (sw * 0.20);
            x2 = (int) (sw * 0.80);
        }
        notifyStatus("正在滑動畫面…");
        runtime.post("/swipe", new JSONObject()
                .put("x1", x1).put("y1", y1)
                .put("x2", x2).put("y2", y2)
                .put("duration", 320));
        sleepQuietly(550);
        return captureAndAnnotate(true, "scrolled_" + dir);
    }

    private JSONObject captureAndAnnotate(boolean ok, String note) throws Exception {
        JSONObject nodesResp = runtime.get("/nodes");
        String pkg = nodesResp.optString("package", "");
        int sw = Math.max(1, nodesResp.optInt("screenWidth", lastScreenWidth));
        int sh = Math.max(1, nodesResp.optInt("screenHeight", lastScreenHeight));
        List<SomElement> elements = extractSomElements(nodesResp);

        synchronized (snapshotLock) {
            lastElements = elements;
            lastScreenWidth = sw;
            lastScreenHeight = sh;
            lastPackage = pkg;
        }

        // Build candidates JSON for LiveVisionController.sendAnnotatedScreenFile
        JSONArray somCandidates = new JSONArray();
        JSONArray compactList = new JSONArray();
        for (SomElement el : elements) {
            somCandidates.put(new JSONObject()
                    .put("index", el.index)
                    .put("bounds", new JSONObject()
                            .put("left", el.left)
                            .put("top", el.top)
                            .put("right", el.right)
                            .put("bottom", el.bottom)));
            String tag = "#" + el.index
                    + (el.editable ? " [input]" : (el.clickable ? " [btn]" : ""))
                    + " " + el.label;
            compactList.put(tag);
        }

        boolean visualSent = false;
        try {
            JSONObject shot = runtime.post("/screenshot", new JSONObject());
            String path = shot.optString("path", "");
            if (shot.optBoolean("success", false) && !path.isEmpty() && vision != null) {
                visualSent = vision.sendAnnotatedScreenFile(path, somCandidates, sw, sh);
            }
        } catch (Exception e) {
            Log.w(TAG, "Screenshot/SoM send failed: " + e.getMessage());
        }

        JSONObject out = new JSONObject()
                .put("ok", ok)
                .put("app", pkg)
                .put("audioPlaying", isAudioPlaying())
                .put("visualSent", visualSent)
                .put("elements", compactList);
        if (note != null && !note.isEmpty()) {
            out.put("note", note);
        }
        Log.i(TAG, "DirectAgent result: ok=" + ok + " app=" + pkg
                + " audio=" + out.optBoolean("audioPlaying", false)
                + " items=" + compactList.length()
                + " visual=" + visualSent
                + " note=" + (note == null ? "" : note));
        return out;
    }

    private List<SomElement> extractSomElements(JSONObject nodesResp) {
        List<SomElement> result = new ArrayList<>();
        if (nodesResp == null) return result;
        JSONArray nodes = nodesResp.optJSONArray("nodes");
        if (nodes == null) return result;

        int sw = Math.max(1, nodesResp.optInt("screenWidth", lastScreenWidth));
        int sh = Math.max(1, nodesResp.optInt("screenHeight", lastScreenHeight));

        final class RawNode {
            final String label;
            final String cls;
            final int left, top, right, bottom;
            final boolean clickable, editable;

            RawNode(String label, String cls, int left, int top, int right, int bottom,
                    boolean clickable, boolean editable) {
                this.label = label;
                this.cls = cls;
                this.left = left;
                this.top = top;
                this.right = right;
                this.bottom = bottom;
                this.clickable = clickable;
                this.editable = editable;
            }
        }

        List<RawNode> all = new ArrayList<>();
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.optJSONObject(i);
            if (n == null) continue;
            JSONObject b = n.optJSONObject("bounds");
            if (b == null) continue;
            int left = b.optInt("left", 0);
            int top = b.optInt("top", 0);
            int right = b.optInt("right", 0);
            int bottom = b.optInt("bottom", 0);
            int w = right - left;
            int h = bottom - top;
            if (w < 18 || h < 18) continue;
            if (right <= 0 || bottom <= 0 || left >= sw || top >= sh) continue;
            if (w > sw * 0.96 && h > sh * 0.85) continue;

            boolean clickable = n.optBoolean("clickable", false);
            boolean editable = n.optBoolean("editable", false);
            String text = n.optString("text", "").trim();
            String desc = n.optString("desc", "").trim();
            String label = !text.isEmpty() ? text : desc;
            if (label.contains("在搜尋列中輸入建議") || label.contains("Insert suggestion")) {
                continue;
            }
            if (!clickable && !editable && label.isEmpty()) continue;
            all.add(new RawNode(label, n.optString("class", ""), left, top, right, bottom, clickable, editable));
        }

        // Pass 1: Collect clickable/editable containers first (1 row = 1 clean #id).
        for (RawNode rn : all) {
            if (result.size() >= MAX_SOM_ELEMENTS) break;
            if (!rn.clickable && !rn.editable) continue;
            int w = rn.right - rn.left;
            int h = rn.bottom - rn.top;
            // Skip large scrollable list wrappers so individual rows inside them get numbered.
            if (!rn.editable && w > sw * 0.85 && h > sh * 0.42) continue;

            String label = rn.label;
            if (label.isEmpty() || isNoiseLabel(label)) {
                for (RawNode child : all) {
                    if (child == rn || child.label.isEmpty() || isNoiseLabel(child.label)) continue;
                    if (child.left >= rn.left - 6 && child.right <= rn.right + 6
                            && child.top >= rn.top - 6 && child.bottom <= rn.bottom + 6) {
                        label = child.label;
                        break;
                    }
                }
            }
            if (label.isEmpty() || isNoiseLabel(label)) continue;

            int cx = (rn.left + rn.right) / 2;
            int cy = (rn.top + rn.bottom) / 2;
            if (hasNearbyCenter(result, cx, cy)) continue;

            String role = rn.editable ? "input" : (rn.cls.contains("Button") ? "btn" : "item");
            result.add(new SomElement(
                    result.size() + 1,
                    truncate(label.replace('\n', ' '), 48),
                    role,
                    rn.left, rn.top, rn.right, rn.bottom,
                    rn.editable, rn.clickable));
        }

        // Pass 2: Add standalone non-clickable text only if NOT already inside a clickable row.
        for (RawNode rn : all) {
            if (result.size() >= MAX_SOM_ELEMENTS) break;
            if (rn.clickable || rn.editable) continue;
            if (rn.label.length() < 2 || isNoiseLabel(rn.label)) continue;
            if (isContainedInAnyClickable(result, rn.left, rn.top, rn.right, rn.bottom)) continue;

            int cx = (rn.left + rn.right) / 2;
            int cy = (rn.top + rn.bottom) / 2;
            if (hasNearbyCenter(result, cx, cy)) continue;

            result.add(new SomElement(
                    result.size() + 1,
                    truncate(rn.label.replace('\n', ' '), 48),
                    "item",
                    rn.left, rn.top, rn.right, rn.bottom,
                    false, false));
        }
        return result;
    }

    private static boolean hasNearbyCenter(List<SomElement> list, int cx, int cy) {
        for (SomElement existing : list) {
            if (Math.abs(existing.centerX() - cx) < 28
                    && Math.abs(existing.centerY() - cy) < 28) {
                return true;
            }
        }
        return false;
    }

    private static boolean isContainedInAnyClickable(
            List<SomElement> clickableList, int left, int top, int right, int bottom) {
        for (SomElement c : clickableList) {
            if (!c.clickable && !c.editable) continue;
            if (left >= c.left - 6 && right <= c.right + 6
                    && top >= c.top - 6 && bottom <= c.bottom + 6) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNoiseLabel(String label) {
        if (label == null) return true;
        String s = label.trim();
        if (s.isEmpty()) return true;
        // Generic media subtitles
        if (s.startsWith("歌曲") || s.startsWith("專輯") || s.startsWith("播放列表")
                || s.equals("藝人") || s.startsWith("Song") || s.startsWith("Album")
                || s.startsWith("Playlist") || s.equals("Artist")) {
            return true;
        }
        // Pure group member counts / unread badges like "(2,320)", "(12)", "999+", "15"
        if (s.matches("^\\(?[0-9,]+\\)?\\+?$")) return true;
        // Pure timestamps like "15:39", "上午 9:21", "下午 3:40", "昨天", "Yesterday"
        if (s.matches("^(上午|下午|AM|PM)?\\s*\\d{1,2}:\\d{2}(\\s*(AM|PM))?$")) return true;
        if (s.equals("昨天") || s.equalsIgnoreCase("yesterday")) return true;
        return false;
    }

    private static int[] findRawEditableCenter(JSONObject nodesResp) {
        if (nodesResp == null) return null;
        JSONArray nodes = nodesResp.optJSONArray("nodes");
        if (nodes == null) return null;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.optJSONObject(i);
            if (n == null) continue;
            boolean editable = n.optBoolean("editable", false);
            String cls = n.optString("class", "");
            if (!editable && !cls.contains("EditText")) continue;
            int[] c = validBoundsCenter(n);
            if (c != null) return c;
        }
        return null;
    }

    private static int[] findRawSearchTriggerCenter(JSONObject nodesResp) {
        if (nodesResp == null) return null;
        JSONArray nodes = nodesResp.optJSONArray("nodes");
        if (nodes == null) return null;
        int[] fallback = null;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.optJSONObject(i);
            if (n == null) continue;
            String text = n.optString("text", "").trim();
            String desc = n.optString("desc", "").trim();
            String label = !text.isEmpty() ? text : desc;
            if (label.isEmpty()) continue;
            String low = label.toLowerCase(Locale.ROOT);
            if (low.contains("搜尋結果") || low.contains("清除") || low.contains("熱門搜尋")) {
                continue;
            }
            int[] c = validBoundsCenter(n);
            if (c == null) continue;
            if (low.equals("搜尋") || low.equals("search")
                    || low.contains("藝人、歌曲") || low.contains("artists, songs")) {
                return c;
            }
            if (fallback == null && (low.startsWith("搜尋") || low.startsWith("search"))) {
                fallback = c;
            }
        }
        return fallback;
    }

    private static int[] findRawTopSearchBarCenter(JSONObject nodesResp) {
        if (nodesResp == null) return null;
        JSONArray nodes = nodesResp.optJSONArray("nodes");
        if (nodes == null) return null;
        int sh = Math.max(1, nodesResp.optInt("screenHeight", 2400));
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.optJSONObject(i);
            if (n == null) continue;
            String text = n.optString("text", "").trim();
            String desc = n.optString("desc", "").trim();
            String label = !text.isEmpty() ? text : desc;
            if (label.isEmpty()) continue;
            String low = label.toLowerCase(Locale.ROOT);
            int[] c = validBoundsCenter(n);
            if (c == null || c[1] > sh * 0.35) continue;
            if (low.contains("搜尋") || low.contains("search")
                    || low.contains("藝人") || low.contains("歌曲")
                    || low.contains("apple music")) {
                return c;
            }
        }
        return null;
    }

    private static int[] validBoundsCenter(JSONObject node) {
        JSONObject b = node.optJSONObject("bounds");
        if (b == null) return null;
        int left = b.optInt("left", 0);
        int top = b.optInt("top", 0);
        int right = b.optInt("right", 0);
        int bottom = b.optInt("bottom", 0);
        if (right - left < 16 || bottom - top < 16 || right <= 0 || bottom <= 0) {
            return null;
        }
        return new int[]{(left + right) / 2, (top + bottom) / 2};
    }

    private static int[] findRawLabelCenter(JSONObject nodesResp, String target) {
        if (nodesResp == null || target == null || target.trim().isEmpty()) return null;
        JSONArray nodes = nodesResp.optJSONArray("nodes");
        if (nodes == null) return null;
        String lowTarget = target.trim().toLowerCase(Locale.ROOT);
        int[] partial = null;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.optJSONObject(i);
            if (n == null) continue;
            String text = n.optString("text", "").trim();
            String desc = n.optString("desc", "").trim();
            String label = !text.isEmpty() ? text : desc;
            if (label.isEmpty()) continue;
            int[] c = validBoundsCenter(n);
            if (c == null) continue;
            String low = label.toLowerCase(Locale.ROOT);
            if (low.equals(lowTarget)) return c;
            if (partial == null && (low.contains(lowTarget) || (low.length() >= 2 && lowTarget.contains(low)))) {
                partial = c;
            }
        }
        return partial;
    }

    private static SomElement findByLabel(List<SomElement> elements, String target) {
        String lowTarget = target.toLowerCase(Locale.ROOT);
        for (SomElement el : elements) {
            if (el.label.equalsIgnoreCase(target)) return el;
        }
        for (SomElement el : elements) {
            if (el.label.toLowerCase(Locale.ROOT).contains(lowTarget)) return el;
        }
        for (SomElement el : elements) {
            if (lowTarget.contains(el.label.toLowerCase(Locale.ROOT)) && el.label.length() >= 2) {
                return el;
            }
        }
        return null;
    }

    private boolean isAudioPlaying() {
        if (appContext == null) return false;
        try {
            AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            return am != null && am.isMusicActive();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void notifyStatus(String msg) {
        if (statusCallback != null && msg != null && !msg.isEmpty()) {
            statusCallback.onStatus(msg);
        }
    }

    private static JSONObject errorJson(String message) {
        JSONObject out = new JSONObject();
        try {
            out.put("ok", false).put("error", message);
        } catch (Exception ignored) {}
        return out;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
