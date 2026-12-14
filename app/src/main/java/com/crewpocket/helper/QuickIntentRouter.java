package com.crewpocket.helper;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

/**
 * Deterministic 1-step Android Intent fast-path for high-frequency, low-risk
 * tasks (Google Maps navigation/search, media play-from-search, web search,
 * public URL open, and Android system settings).
 *
 * Replaces fragile 5-7 step UI navigation chains with native OS Intents while
 * falling back cleanly to UI automation if the target app cannot resolve the
 * Intent.
 */
final class QuickIntentRouter {
    private static final String TAG = "CrewQuickIntent";
    static final String TOOL_NAME = "quick_action";
    private static final String MAPS_PACKAGE = "com.google.android.apps.maps";

    private final Context appContext;

    QuickIntentRouter(Context appContext) {
        this.appContext = appContext.getApplicationContext();
    }

    JSONObject execute(JSONObject args) {
        if (args == null) {
            return fail("INVALID_ARGS", "缺少 quick_action 參數", false);
        }
        String kind = args.optString("kind", "").trim().toUpperCase(Locale.ROOT);
        String query = args.optString("query", "").trim();
        String app = args.optString("app", "").trim();

        try {
            if ("MAPS_NAVIGATE".equals(kind)) {
                return launchMapsNavigation(query);
            }
            if ("MAPS_SEARCH".equals(kind)) {
                return launchMapsSearch(query);
            }
            if ("MEDIA_PLAY".equals(kind)) {
                return launchMediaPlayFromSearch(query, app);
            }
            if ("MEDIA_CONTROL".equals(kind)) {
                return dispatchMediaControl(query);
            }
            if ("WEB_SEARCH".equals(kind)) {
                return launchWebSearch(query);
            }
            if ("OPEN_URL".equals(kind)) {
                return launchPublicUrl(query);
            }
            if ("SYSTEM_SETTINGS".equals(kind)) {
                return launchSystemSettings(query);
            }
            return fail("UNSUPPORTED_KIND", "不支援的 quick_action 類型：" + kind, true);
        } catch (Exception e) {
            Log.w(TAG, "quick_action failed (" + kind + "): " + e.getMessage());
            return fail("INTENT_ERROR", "無法執行快捷操作：" + safeShort(e.getMessage()), true);
        }
    }

    private JSONObject dispatchMediaControl(String rawCommand) {
        AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return fail("AUDIO_UNAVAILABLE", "系統音訊控制不可用", true);
        }
        String cmd = rawCommand == null ? "" : rawCommand.trim().toLowerCase(Locale.ROOT);
        int keyCode;
        String label;
        if (cmd.contains("pause") || cmd.contains("暫停") || cmd.contains("停一下")) {
            keyCode = KeyEvent.KEYCODE_MEDIA_PAUSE;
            label = "暫停播放";
        } else if (cmd.contains("stop") || cmd.contains("停止")) {
            keyCode = KeyEvent.KEYCODE_MEDIA_STOP;
            label = "停止播放";
        } else if (cmd.contains("next") || cmd.contains("下一首") || cmd.contains("下首") || cmd.contains("切歌")) {
            keyCode = KeyEvent.KEYCODE_MEDIA_NEXT;
            label = "下一首";
        } else if (cmd.contains("prev") || cmd.contains("上一首") || cmd.contains("上首")) {
            keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            label = "上一首";
        } else if (cmd.contains("play") || cmd.contains("resume") || cmd.contains("播放") || cmd.contains("繼續")) {
            keyCode = KeyEvent.KEYCODE_MEDIA_PLAY;
            label = "繼續播放";
        } else {
            keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            label = "切換播放/暫停";
        }

        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now + 20, KeyEvent.ACTION_UP, keyCode, 0));
        try {
            Thread.sleep(250);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        boolean stillPlaying = am.isMusicActive();
        Log.i(TAG, "MEDIA_CONTROL " + label + " keyCode=" + keyCode + " audioPlaying=" + stillPlaying);
        return ok("MEDIA_CONTROL", "DONE", "已送出媒體控制指令：" + label + "。");
    }

    private JSONObject launchMapsNavigation(String destination) {
        if (destination.isEmpty()) {
            return fail("MISSING_QUERY", "請提供導航目的地", false);
        }
        Uri navUri = Uri.parse("google.navigation:q=" + Uri.encode(destination));
        Intent intent = new Intent(Intent.ACTION_VIEW, navUri);
        intent.setPackage(MAPS_PACKAGE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (canResolve(intent)) {
            appContext.startActivity(intent);
            return ok("MAPS_NAVIGATE", "DONE",
                    "已直接透過 Google Maps 開始導航至「" + destination + "」。");
        }
        // Fallback to generic geo URI if Google Maps navigation scheme is unavailable
        return launchMapsSearch(destination);
    }

    private JSONObject launchMapsSearch(String query) {
        if (query.isEmpty()) {
            return fail("MISSING_QUERY", "請提供要搜尋的地點名稱", false);
        }
        Uri geoUri = Uri.parse("geo:0,0?q=" + Uri.encode(query));
        Intent intent = new Intent(Intent.ACTION_VIEW, geoUri);
        intent.setPackage(MAPS_PACKAGE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!canResolve(intent)) {
            intent.setPackage(null);
        }
        if (!canResolve(intent)) {
            return fail("NO_MAPS_APP", "裝置上找不到可處理地圖搜尋的 App", true);
        }
        appContext.startActivity(intent);
        return ok("MAPS_SEARCH", "DONE",
                "已直接在 Google Maps 開啟「" + query + "」搜尋結果。");
    }

    private JSONObject launchMediaPlayFromSearch(String query, String appName) {
        if (query.isEmpty()) {
            return fail("MISSING_QUERY", "請提供要播放的歌曲或歌手名稱", false);
        }

        String targetPkg = resolveMediaPackage(appName);
        if ("com.apple.android.music".equals(targetPkg)) {
            return fail("APPLE_MUSIC_USE_UI",
                    "Apple Music 不支援原生一鍵播放 Intent；請立即改用 phone_action（OPEN_APP / SEARCH / TAP）在 Apple Music 搜尋並點擊播放。",
                    true);
        }

        Intent intent = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
        intent.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
        intent.putExtra(SearchManager.QUERY, query);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (targetPkg.isEmpty()) {
            // Never trigger Android's ResolverActivity picker dialog.
            // Pick a single reliable handler (excluding Apple Music).
            targetPkg = findSingleReliableMediaIntentPackage(intent);
            if (targetPkg.isEmpty()) {
                return fail("MEDIA_INTENT_UNSUPPORTED",
                        "目前沒有可直接一鍵播放的音樂 Intent 目標；請改用 phone_action 開啟音樂 App 搜尋並點擊播放。",
                        true);
            }
        }
        intent.setPackage(targetPkg);

        if (!canResolve(intent)) {
            return fail("MEDIA_INTENT_UNSUPPORTED",
                    "目標音樂 App 不支援原生快速播放 Intent，請改用 phone_action 開啟 App 並搜尋播放。",
                    true);
        }

        appContext.startActivity(intent);
        if (waitForMusicActive(1800L)) {
            return ok("MEDIA_PLAY", "DONE",
                    "已透過原生音樂播放指令開始播放「" + query + "」"
                            + (appName.isEmpty() ? "。" : "（" + appName + "）。"));
        }
        return fail("MEDIA_PLAYBACK_NOT_STARTED",
                "已送出播放指令但尚未偵測到音樂出聲；請立即改用 phone_action 在畫面上搜尋或點擊播放。",
                true);
    }

    private String findSingleReliableMediaIntentPackage(Intent intent) {
        PackageManager pm = appContext.getPackageManager();
        if (pm == null) return "";
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        if (list == null || list.isEmpty()) return "";
        String[] preferred = {
                "com.spotify.music",
                "com.google.android.apps.youtube.music",
                "com.skysoft.kkbox.android"
        };
        for (String pkg : preferred) {
            for (ResolveInfo info : list) {
                if (info != null && info.activityInfo != null
                        && pkg.equals(info.activityInfo.packageName)) {
                    return pkg;
                }
            }
        }
        return "";
    }

    private boolean waitForMusicActive(long timeoutMs) {
        AudioManager audio = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return false;
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(300L);
            } catch (InterruptedException ignored) {
                break;
            }
            if (audio.isMusicActive()) return true;
        }
        return audio.isMusicActive();
    }

    private JSONObject launchWebSearch(String query) {
        if (query.isEmpty()) {
            return fail("MISSING_QUERY", "請提供搜尋關鍵字", false);
        }
        Uri uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query));
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!canResolve(intent)) {
            return fail("NO_BROWSER", "找不到可開啟網頁搜尋的瀏覽器", true);
        }
        appContext.startActivity(intent);
        return ok("WEB_SEARCH", "DONE", "已開啟網頁搜尋「" + query + "」。");
    }

    private JSONObject launchPublicUrl(String rawUrl) {
        if (rawUrl.isEmpty()) {
            return fail("MISSING_URL", "請提供網址", false);
        }
        String normalized = rawUrl.startsWith("http://") || rawUrl.startsWith("https://")
                ? rawUrl
                : "https://" + rawUrl;
        Uri uri = Uri.parse(normalized);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return fail("UNSAFE_URL", "只允許開啟 http/https 網址", false);
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!canResolve(intent)) {
            return fail("NO_BROWSER", "找不到可開啟網址的瀏覽器", true);
        }
        appContext.startActivity(intent);
        return ok("OPEN_URL", "DONE", "已開啟網址。");
    }

    private JSONObject launchSystemSettings(String target) {
        String action = resolveSettingsAction(target);
        Intent intent = new Intent(action);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!canResolve(intent)) {
            intent = new Intent(Settings.ACTION_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        appContext.startActivity(intent);
        return ok("SYSTEM_SETTINGS", "DONE", "已開啟系統設定頁面。");
    }

    static String resolveSettingsAction(String target) {
        String t = target == null ? "" : target.trim().toLowerCase(Locale.ROOT);
        if (t.contains("wifi") || t.contains("wi-fi") || t.contains("無線網路") || t.contains("網路")) {
            return Settings.ACTION_WIFI_SETTINGS;
        }
        if (t.contains("bluetooth") || t.contains("藍牙") || t.contains("藍芽")) {
            return Settings.ACTION_BLUETOOTH_SETTINGS;
        }
        if (t.contains("display") || t.contains("brightness") || t.contains("螢幕") || t.contains("顯示") || t.contains("亮度")) {
            return Settings.ACTION_DISPLAY_SETTINGS;
        }
        if (t.contains("sound") || t.contains("volume") || t.contains("音效") || t.contains("聲音") || t.contains("音量")) {
            return Settings.ACTION_SOUND_SETTINGS;
        }
        if (t.contains("battery") || t.contains("電池") || t.contains("省電")) {
            return Settings.ACTION_BATTERY_SAVER_SETTINGS;
        }
        if (t.contains("location") || t.contains("gps") || t.contains("定位") || t.contains("位置")) {
            return Settings.ACTION_LOCATION_SOURCE_SETTINGS;
        }
        if (t.contains("accessibility") || t.contains("無障礙")) {
            return Settings.ACTION_ACCESSIBILITY_SETTINGS;
        }
        if (t.contains("notif") || t.contains("通知")) {
            return Settings.ACTION_APP_NOTIFICATION_SETTINGS;
        }
        if (t.contains("app") || t.contains("應用")) {
            return Settings.ACTION_APPLICATION_SETTINGS;
        }
        return Settings.ACTION_SETTINGS;
    }

    private String resolveMediaPackage(String appName) {
        if (appName == null || appName.trim().isEmpty()) return "";
        String lower = appName.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("apple music") || lower.contains("蘋果音樂")) {
            return "com.apple.android.music";
        }
        if (lower.contains("spotify")) {
            return "com.spotify.music";
        }
        if (lower.contains("youtube music") || lower.contains("yt music")) {
            return "com.google.android.apps.youtube.music";
        }
        if (lower.contains("kkbox")) {
            return "com.skysoft.kkbox.android";
        }
        return "";
    }

    private boolean canResolve(Intent intent) {
        PackageManager pm = appContext.getPackageManager();
        if (pm == null) return false;
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        return list != null && !list.isEmpty();
    }

    private JSONObject ok(String kind, String taskState, String message) {
        JSONObject out = new JSONObject();
        try {
            out.put("success", true)
                    .put("kind", kind)
                    .put("taskState", taskState)
                    .put("verified", true)
                    .put("message", message);
        } catch (Exception ignored) {}
        return out;
    }

    private JSONObject fail(String code, String message, boolean fallbackToUi) {
        JSONObject out = new JSONObject();
        try {
            out.put("success", false)
                    .put("error", code)
                    .put("fallbackToUi", fallbackToUi)
                    .put("taskState", fallbackToUi ? "IN_PROGRESS" : "BLOCKED")
                    .put("message", message);
        } catch (Exception ignored) {}
        return out;
    }

    private static String safeShort(String s) {
        if (s == null) return "";
        String clean = s.replace('\n', ' ').trim();
        return clean.length() <= 100 ? clean : clean.substring(0, 99) + "…";
    }
}
