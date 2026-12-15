package com.crewpocket.helper;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Clean 4-tool catalog for direct Gemini 4 Live control (Plan A).
 */
final class LiveToolCatalog {
    private LiveToolCatalog() {}

    static JSONArray build() throws Exception {
        return buildDirect();
    }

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
                .put("description", "Control the Android screen step-by-step. After every action, you automatically receive a fresh screenshot with #1..#40 numbered boxes, an elements list, and audioPlaying status. Keep calling screen_action until the user's goal is completely done.")
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", screenProps)
                        .put("required", new JSONArray().put("action"))));

        tools.put(new JSONObject().put("name", "see_screen")
                .put("description", "Capture a fresh #1..#40 annotated screenshot and element list of the current screen without clicking anything."));

        tools.put(new JSONObject().put("name", "end_voice_session")
                .put("description", "End the live voice call ONLY when the user explicitly asks to hang up or close Crew Helper."));

        return tools;
    }
}
