package com.crewpocket.helper;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 0104: model-facing Gemini Live tool catalog and mode-specific exposure.
 *
 * This is intentionally declaration/filtering only. Runtime execution,
 * authorization, verification, SEND safety and Agent lifecycle remain owned by
 * NativeGeminiLiveClient and the existing Runtime classes.
 */
final class LiveToolCatalog {
    private static final String TAG = "CrewLiveToolCatalog";
    private static final int MAX_TOOL_DESCRIPTION_CHARS = 420;
    private static final int MAX_NESTED_DESCRIPTION_CHARS = 180;

    private LiveToolCatalog() {}

    /**
     * Plan A: Ultra-clean 4-tool catalog for direct Gemini 4 Live control.
     * Eliminates legacy Runtime Contract tools and semantic_v2 friction.
     */
    static JSONArray buildDirect() throws Exception {
        JSONArray tools = new JSONArray();

        JSONObject quickProps = new JSONObject()
                .put("kind", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray()
                                .put("MAPS_NAVIGATE")
                                .put("MAPS_SEARCH")
                                .put("MEDIA_PLAY")
                                .put("MEDIA_CONTROL")
                                .put("WEB_SEARCH")
                                .put("OPEN_URL")
                                .put("SYSTEM_SETTINGS"))
                        .put("description", "1-step Android Intent or system media shortcut type."))
                .put("query", new JSONObject().put("type", "STRING")
                        .put("description", "Destination, place, song/artist, media control (pause, play, resume, next, previous, stop), web query, URL, or setting (wifi, bluetooth, display, sound, battery, location)."))
                .put("app", new JSONObject().put("type", "STRING")
                        .put("description", "Optional media app name for MEDIA_PLAY (e.g. Spotify, YouTube Music, Apple Music)."));
        tools.put(new JSONObject().put("name", "quick_action")
                .put("description", "FAST 1-STEP SHORTCUT for media control (MEDIA_CONTROL: pause/play/next/previous/stop — ALWAYS use this instead of tapping mini-player buttons), Google Maps navigation (MAPS_NAVIGATE), Maps search (MAPS_SEARCH), web search (WEB_SEARCH), URLs (OPEN_URL), system settings (SYSTEM_SETTINGS), or music playback (MEDIA_PLAY). If it returns fallbackToUi=true, immediately use screen_action instead.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", quickProps)
                        .put("required", new JSONArray().put("kind"))));

        JSONObject screenProps = new JSONObject()
                .put("action", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray()
                                .put("open_app")
                                .put("search")
                                .put("tap")
                                .put("type")
                                .put("scroll")
                                .put("back")
                                .put("home"))
                        .put("description", "Action to perform. 'search' automatically opens the app's search bar, types text, and submits in ONE step."))
                .put("target", new JSONObject().put("type", "STRING")
                        .put("description", "For open_app: app name (e.g. Apple Music, YouTube, LINE). For tap: exact visible text label (e.g. song title) when no matching #id is listed — never guess a nearby #id."))
                .put("id", new JSONObject().put("type", "INTEGER")
                        .put("description", "For tap: the #number badge (1..40) shown on the latest annotated screenshot and elements list. Only use an id whose text actually matches what you want to tap."))
                .put("text", new JSONObject().put("type", "STRING")
                        .put("description", "For search or type: exact text to enter."))
                .put("submit", new JSONObject().put("type", "BOOLEAN")
                        .put("description", "For type: true to press Enter/Search after typing. Default false."))
                .put("direction", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray().put("down").put("up").put("left").put("right"))
                        .put("description", "For scroll: direction of content to reveal (down = scroll down to see lower items)."))
                .put("x", new JSONObject().put("type", "NUMBER")
                        .put("description", "For tap fallback only when an icon has no #id: normalized 0..1000 x coordinate on the screenshot."))
                .put("y", new JSONObject().put("type", "NUMBER")
                        .put("description", "For tap fallback only when an icon has no #id: normalized 0..1000 y coordinate on the screenshot."));
        tools.put(new JSONObject().put("name", "screen_action")
                .put("description", "Control the Android screen step-by-step. After every action, you automatically receive a fresh screenshot with #1..#20 numbered boxes, an elements list, and audioPlaying status. Keep calling screen_action until the user's goal is completely done.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", screenProps)
                        .put("required", new JSONArray().put("action"))));

        tools.put(new JSONObject().put("name", "see_screen")
                .put("description", "Capture a fresh #1..#20 annotated screenshot and element list of the current screen without clicking anything."));

        tools.put(new JSONObject().put("name", "end_voice_session")
                .put("description", "End the live voice call ONLY when the user explicitly asks to hang up or close Crew Helper."));

        return tools;
    }

    static JSONArray build() throws Exception {
        JSONArray tools = new JSONArray();
        JSONObject quickActionProperties = new JSONObject()
                .put("kind", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray()
                                .put("MAPS_NAVIGATE")
                                .put("MAPS_SEARCH")
                                .put("MEDIA_PLAY")
                                .put("WEB_SEARCH")
                                .put("OPEN_URL")
                                .put("SYSTEM_SETTINGS"))
                        .put("description", "Deterministic 1-step Android Intent shortcut type."))
                .put("query", new JSONObject().put("type", "STRING")
                        .put("description", "Destination, place, song/artist, web query, URL, or setting name (wifi, bluetooth, display, sound, battery, location)."))
                .put("app", new JSONObject().put("type", "STRING")
                        .put("description", "Optional media app name for MEDIA_PLAY (e.g. Apple Music, Spotify, YouTube Music)."));
        tools.put(new JSONObject().put("name", "quick_action")
                .put("description",
                        "FAST 1-STEP ANDROID INTENT SHORTCUT. Always prefer this over multi-step UI clicks for: Google Maps turn-by-turn navigation (MAPS_NAVIGATE), Google Maps place search (MAPS_SEARCH), native music search-and-play (MEDIA_PLAY), web search (WEB_SEARCH), public URLs (OPEN_URL), and system settings (SYSTEM_SETTINGS). If it returns fallbackToUi=true, continue seamlessly with phone_action.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", quickActionProperties)
                        .put("required", new JSONArray().put("kind"))));
        JSONObject phoneActionProperties = new JSONObject()
                .put("action", new JSONObject().put("type", "STRING")
                                .put("enum", new JSONArray()
                                .put("OPEN_APP").put("SEARCH").put("COMMIT_SEARCH").put("TAP").put("TYPE")
                                .put("SCROLL").put("BACK").put("HOME").put("TAKE_PHOTO"))
                        .put("description", "Choose exactly one semantic next action; Runtime decides Android implementation."))
                .put("target", new JSONObject().put("type", "STRING")
                        .put("description", "Human semantic target or App name. Examples: Google, Search, Wi-Fi, first result. Never pass Android resource IDs. For visual TAP fallback this target is still required as the human-readable action being attempted."))
                .put("element_id", new JSONObject().put("type", "STRING")
                        .put("description", "For TAP only: exact opaque screen.items[].id from the latest inspect/tool screen when available. Never invent or reuse it after the screen changes. Prefer this over label-only TAP for a specific visible item."))
                .put("visual_lease_id", new JSONObject().put("type", "STRING")
                        .put("description", "Visual TAP fallback only: exact screen.visualTapLease.id returned by the latest inspect_ui. Never invent or reuse it."))
                .put("visual_x", new JSONObject().put("type", "NUMBER")
                        .put("description", "Visual TAP fallback only: x in normalized 0..1000 coordinates on the latest inspect_ui screenshot. Requires target + visual_lease_id + visual_y."))
                .put("visual_y", new JSONObject().put("type", "NUMBER")
                        .put("description", "Visual TAP fallback only: y in normalized 0..1000 coordinates on the latest inspect_ui screenshot. Requires target + visual_lease_id + visual_x."))
                .put("text", new JSONObject().put("type", "STRING")
                        .put("description", "For TYPE: exact text to put into the current visible editable field (settings, system prompt, form, note field, search box, or chat composer). TYPE never submits. For SEARCH: the query."))
                .put("direction", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray().put("forward").put("backward").put("left").put("right"))
                        .put("description", "Only for SCROLL. This is CONTENT/NAVIGATION direction, never finger gesture direction. right = reveal content on the right (Runtime drags finger left); left = reveal content on the left (finger right); forward = reveal later/below content (finger up); backward = reveal earlier/above content (finger down). Runtime owns the physical gesture."))
                .put("distance", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray().put("short").put("normal").put("long").put("page"))
                        .put("description", "Optional SCROLL distance."))
                .put("camera", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray().put("FRONT").put("BACK"))
                        .put("description", "For TAKE_PHOTO only. FRONT for selfie/front camera; BACK for the rear camera. Omit only when the user did not specify; Runtime defaults to BACK."))
                .put("purpose", new JSONObject().put("type", "STRING")
                        .put("enum", new JSONArray().put("CAPTURE").put("INSPECT"))
                        .put("description", "For TAKE_PHOTO only. CAPTURE means the user only wants a photo saved. INSPECT means the photo is visual evidence needed to answer or continue the task, so Runtime sends a compact copy back to vision. Default CAPTURE."));
        tools.put(new JSONObject().put("name", "phone_action")
                .put("description",
                        "FOREGROUND PHYSICAL SCREEN ONLY. Virtual/background-display control is unavailable; if requested, explain the limitation instead of silently operating the physical screen. Perform exactly ONE semantic phone step. Choose WHAT: OPEN_APP, SEARCH, COMMIT_SEARCH, TAP, TYPE, SCROLL, BACK, HOME or TAKE_PHOTO; Runtime owns HOW and verification. For a user goal 'search for artist and play', SEARCH alone is not completion: use TAP on the artist/song result, then TAP on a verified Play control; NEVER invent action=PLAY, only TAP.  TAKE_PHOTO is deterministic and must be preferred over TAP on a shutter button. Use purpose=CAPTURE when the user only wants the photo saved; use purpose=INSPECT when the captured scene is needed to answer, identify, verify, read, or continue the task. Use camera=FRONT for selfies and camera=BACK for the rear camera. For TAP, prefer latest screen.items[].id, then target. Only when inspect_ui visually shows a low-risk target that has no usable semantic item, use the one-shot screen.visualTapLease with target + visual_lease_id + normalized visual_x/visual_y. Never use visual TAP for SEND, payment, deletion, account, credential or other sensitive commits. TYPE never submits. SEARCH owns query entry; do not manually TAP+TYPE a search. Use send_text only for message submission.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", phoneActionProperties)
                        .put("required", new JSONArray().put("action"))));
        // Read-only and generation-scoped: no ADB, screenshot or free-form logs.
        tools.put(new JSONObject().put("name", "inspect_runtime_trace")
                .put("description", "When a phone tool fails or a user requests debugging, read a small sanitized summary for the CURRENT finalized user intent only. Includes bounded event types, failure codes and original tool action, never transcripts, raw arguments, keys or screen contents. Do not call on ordinary success."));
        tools.put(new JSONObject().put("name", "get_recovery_options")
                .put("description", "After a failed phone action, ask Runtime for at most ONE safe alternate next step. This is READ ONLY: options are suggestions, not permission. If Runtime provides one, execute it with its named normal tool once. All authorization and verification gates still apply. Do not call on ordinary success."));
        tools.put(new JSONObject().put("name", "get_selected_region").put("description",
                "METADATA FALLBACK for the latest explicit user-selected region. The frozen visual crop has already been sent to you. If the crop itself answers the user's question, answer directly and DO NOT call this tool. Call only when selected text/package/bounds metadata is actually needed. Never treat crop coordinates as phone coordinates; phone execution still uses semantic Runtime actions and normal verification."));

        tools.put(new JSONObject().put("name", "read_web_page").put("description",
                "Read a public http/https webpage as plain text for understanding. Use this when the user explicitly asks to parse/summarize a URL, including a URL from get_selected_region. No JS, cookies, authentication, localhost, or private-network destinations.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("url", new JSONObject().put("type", "STRING")
                                        .put("description", "Public http/https URL to read")))
                        .put("required", new JSONArray().put("url"))));
        tools.put(new JSONObject().put("name", "remember_app_guidance").put("description",
                "Store reusable operational guidance for the CURRENT foreground App only when the user explicitly asks Crew to learn/remember it. This is guidance, never authorization or executable code. Do not store personal facts, message text, credentials, OTPs, payment data, or private note content.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("title", new JSONObject().put("type", "STRING")
                                        .put("description", "Optional short label for the learned app guidance"))
                                .put("guidance", new JSONObject().put("type", "STRING")
                                        .put("description", "Concise reusable operational guidance for this app")))
                        .put("required", new JSONArray().put("guidance"))));
        tools.put(new JSONObject().put("name", "list_app_guidance").put("description",
                "Read operational guidance already known for the CURRENT foreground App when the user asks what Crew has learned. Do not call this as a required pre-step for ordinary phone actions; use remember_app_guidance for explicit teaching."));

        tools.put(new JSONObject()
                .put("name", "list_app_capabilities")
                .put("description",
                        "List deterministic Deep Link / Android Intent capabilities currently known for an installed app. Use this when a suitable capability id was not already provided in appCapabilities context. Never invent capability ids.")
                .put("parameters", new JSONObject()
                        .put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("app", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Optional human App name. Omit to use the current foreground App."))
                                .put("package", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Optional exact Android package when already known.")))));
        tools.put(new JSONObject()
                .put("name", "run_app_capability")
                .put("description",
                        "Execute one LOW-RISK deterministic app capability previously returned by appCapabilities/list_app_capabilities. Runtime owns the URI/Intent template and verification. Never invent capability ids or URI schemes. If unavailable or rejected, fall back to normal phone_action UI execution.")
                .put("parameters", new JSONObject()
                        .put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("app", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Optional human App name."))
                                .put("package", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Optional exact Android package when known."))
                                .put("capability", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Exact capability id returned by Runtime."))
                                .put("params", new JSONObject()
                                        .put("type", "OBJECT")
                                        .put("description", "Named parameters required by that capability, using exactly the keys Runtime listed.")))
                        .put("required", new JSONArray().put("capability"))));

        tools.put(new JSONObject().put("name", "inspect_ui").put("description",
                "Get one fresh full-screen visual observation when current evidence is insufficient. Use for rendered text, charts, WebView/custom UI or post-action verification. If a user-selected crop already answers the question, answer from that crop instead. Do not repeatedly inspect an unchanged screen."));
        tools.put(new JSONObject().put("name", "wait").put("description",
                "Wait for a screen condition after an asynchronous action. Runtime polls and returns the latest state.")
                .put("parameters", new JSONObject().put("type", "OBJECT").put("properties", new JSONObject()
                        .put("condition", new JSONObject().put("type", "STRING")
                                .put("enum", new JSONArray().put("screen_change").put("element_appears").put("element_disappears"))
                                .put("description", "Condition to wait for (default screen_change)"))
                        .put("element_id", new JSONObject().put("type", "STRING")
                                .put("description", "Optional element id only when inspect_ui explicitly returned one for a wait condition."))
                        .put("timeout_ms", new JSONObject().put("type", "INTEGER")
                                .put("description", "Maximum wait milliseconds (default 5000, max 15000)")))));
        tools.put(new JSONObject()
                .put("name", "wait_then_action")
                .put("description",
                        "Create one background watcher only when the user explicitly asks to wait for a future phone condition. Runtime waits without Gemini polling, then performs one same-app low-risk action or NOTIFY. Never use it for message sending, payment, purchase, deletion, account changes, credentials, or other sensitive commits. TAP targets stay semantic, never coordinates.")
                .put("parameters", new JSONObject()
                        .put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("condition", new JSONObject()
                                        .put("type", "STRING")
                                        .put("enum", new JSONArray()
                                                .put("text_appears")
                                                .put("text_disappears")
                                                .put("button_appears")
                                                .put("element_enabled")
                                                .put("screen_change")
                                                .put("app_opened"))
                                        .put("description", "Future condition to wait for."))
                                .put("condition_text", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "For text_appears/text_disappears/button_appears/element_enabled: visible semantic text/content description/id of the target. For app_opened: App name or package such as Google Maps or com.google.android.apps.maps."))
                                .put("action", new JSONObject()
                                        .put("type", "STRING")
                                        .put("enum", new JSONArray()
                                                .put("TAP")
                                                .put("TYPE")
                                                .put("BACK")
                                                .put("HOME")
                                                .put("COMMIT_SEARCH")
                                                .put("NOTIFY"))
                                        .put("description", "Exactly one follow-up action. NOTIFY performs no phone mutation."))
                                .put("target", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Semantic visible target for TAP only, e.g. 下一步. Never coordinates."))
                                .put("text", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Text for TYPE only. Runtime requires a focused editable field and never submits it."))
                                .put("interval_seconds", new JSONObject()
                                        .put("type", "INTEGER")
                                        .put("description", "Fallback polling interval, 5–60 seconds; default 5. Accessibility events normally wake the task immediately."))
                                .put("timeout_minutes", new JSONObject()
                                        .put("type", "INTEGER")
                                        .put("description", "Expiry, 1–60 minutes; default 10."))
                                .put("label", new JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Optional short human-readable label.")))
                        .put("required", new JSONArray()
                                .put("condition")
                                .put("action"))));
        tools.put(new JSONObject().put("name", "send_text").put("description",
                "Submit one message in the CURRENT visible chat only on this turn’s explicit send request. Runtime verifies the chat composer and send surface. Never search/switch recipients for send_text. TYPE-only requests use phone_action(TYPE).")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", new JSONObject()
                                .put("text", new JSONObject().put("type", "STRING")
                                        .put("description", "Use the exact message text requested by this user turn.")))
                        .put("required", new JSONArray().put("text"))));
        tools.put(new JSONObject().put("name", "schedule_reminder").put("description", "Set a countdown timer / reminder in seconds. When time is up, the assistant vibrates and announces the message.").put("parameters", new JSONObject().put("type", "OBJECT").put("properties", new JSONObject().put("delay_seconds", new JSONObject().put("type", "NUMBER").put("description", "Delay in seconds, e.g. 300 for 5 minutes")).put("message", new JSONObject().put("type", "STRING").put("description", "Reminder text to speak when timer expires")).put("label", new JSONObject().put("type", "STRING").put("description", "Short label for the timer"))).put("required", new JSONArray().put("delay_seconds"))));
        tools.put(new JSONObject().put("name", "list_active_schedules").put("description", "List all currently active timers and explicitly requested condition waits with their remaining time.").put("parameters", new JSONObject().put("type", "OBJECT").put("properties", new JSONObject())));
        tools.put(new JSONObject().put("name", "cancel_schedule").put("description", "Cancel one or all active timers/condition waits.").put("parameters", new JSONObject().put("type", "OBJECT").put("properties", new JSONObject().put("task_id", new JSONObject().put("type", "STRING").put("description", "Optional task ID to cancel, e.g. 'timer_1'")).put("label_hint", new JSONObject().put("type", "STRING").put("description", "Optional keyword/label of the timer to cancel")).put("cancel_all", new JSONObject().put("type", "BOOLEAN").put("description", "Set true to cancel all active timers and condition waits")))));
        tools.put(new JSONObject().put("name", "take_screenshot").put("description", "Capture the phone screen ONLY when inspect_ui has no nodes (e.g. Canvas, Unity, WebGL, custom game UI) or user explicitly requests it."));
        tools.put(new JSONObject().put("name", "end_voice_session").put("description", "End the voice call only for an explicit call-ending command: '結束通話', '掛斷電話', or '退出語音助理'. Never infer this from '關閉', '退出', '再見', '先這樣', or a request to close an app, window, or feature."));
        JSONArray exposed = new JSONArray();
        for (int i = 0; i < tools.length(); i++) {
            JSONObject tool = tools.optJSONObject(i);
            if (tool != null && isNormalPhoneModelTool(tool.optString("name", ""))) {
                compactDescriptions(tool, 0);
                exposed.put(tool.put("behavior", "NON_BLOCKING"));
            }
        }
        Log.i(TAG, "Model tool surface: " + exposed.length());
        return exposed;
    }

    private static boolean isNormalPhoneModelTool(String name) {
        return "quick_action".equals(name)
                || "phone_action".equals(name)
                || "inspect_ui".equals(name)
                || "inspect_runtime_trace".equals(name)
                || "get_recovery_options".equals(name)
                || "remember_app_guidance".equals(name)
                || "list_app_guidance".equals(name)
                || "wait_then_action".equals(name)
                || "list_active_schedules".equals(name)
                || "cancel_schedule".equals(name)
                || "send_text".equals(name)
                || "end_voice_session".equals(name);
    }

    private static String compactDescription(
            String text,
            int max) {
        if (text == null) return "";
        String value = text.trim();
        if (value.length() <= max) return value;
        int limit = Math.max(1, max - 1);
        int cut = value.lastIndexOf(' ', limit);
        int sentence = Math.max(
                value.lastIndexOf(". ", limit),
                value.lastIndexOf("; ", limit));
        if (sentence >= Math.max(80, limit / 2)) {
            cut = sentence + 1;
        }
        if (cut < Math.max(40, limit / 2)) cut = limit;
        return value.substring(0, cut).trim() + "…";
    }

    private static void compactDescriptions(
            Object value,
            int depth) throws Exception {
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> keys = object.keys();
            java.util.ArrayList<String> names =
                    new java.util.ArrayList<String>();
            while (keys.hasNext()) names.add(keys.next());
            for (String key : names) {
                Object child = object.opt(key);
                if ("description".equals(key)
                        && child instanceof String) {
                    int max = depth <= 0
                            ? MAX_TOOL_DESCRIPTION_CHARS
                            : MAX_NESTED_DESCRIPTION_CHARS;
                    String text = ((String) child).trim();
                    if (text.length() > max) {
                        object.put(key, compactDescription(text, max));
                    }
                    continue;
                }
                compactDescriptions(child, depth + 1);
            }
        } else if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                compactDescriptions(array.opt(i), depth + 1);
            }
        }
    }

}
