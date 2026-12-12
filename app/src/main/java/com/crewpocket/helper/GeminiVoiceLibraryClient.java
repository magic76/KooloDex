package com.crewpocket.helper;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Reads only the Gemini prebuilt voice catalog; it never logs the API key. */
final class GeminiVoiceLibraryClient {
    private static final String ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/voices";
    private static final int PAGE_SIZE = 50;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    interface Listener {
        void onLoaded(Page page);
        void onError(int statusCode);
    }

    static final class Page {
        final List<VoiceInfo> voices;
        final String nextPageToken;

        Page(List<VoiceInfo> voices, String nextPageToken) {
            this.voices = voices;
            this.nextPageToken = nextPageToken == null ? "" : nextPageToken;
        }
    }

    private GeminiVoiceLibraryClient() { }

    static void list(Context context, String search, String gender,
            String pageToken, Listener listener) {
        if (context == null || listener == null) return;
        Context app = context.getApplicationContext();
        String apiKey = AppConfig.getGeminiApiKey(app);
        if (apiKey == null || apiKey.trim().isEmpty()) {
            MAIN.post(() -> listener.onError(0));
            return;
        }

        Uri.Builder url = Uri.parse(ENDPOINT).buildUpon()
                .appendQueryParameter("type", "prebuilt")
                .appendQueryParameter("page_size", String.valueOf(PAGE_SIZE));
        addQuery(url, "search", search);
        addQuery(url, "gender", gender);
        addQuery(url, "page_token", pageToken);
        Request request = new Request.Builder()
                .url(url.build().toString())
                .header("x-goog-api-key", apiKey.trim())
                .get()
                .build();
        HTTP.newCall(request).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException error) {
                MAIN.post(() -> listener.onError(0));
            }

            @Override public void onResponse(Call call, Response response) {
                try (Response closeable = response) {
                    if (!closeable.isSuccessful() || closeable.body() == null) {
                        int status = closeable.code();
                        MAIN.post(() -> listener.onError(status));
                        return;
                    }
                    JSONObject root = new JSONObject(closeable.body().string());
                    JSONArray items = root.optJSONArray("voices");
                    List<VoiceInfo> voices = new ArrayList<>();
                    for (int i = 0; items != null && i < items.length(); i++) {
                        JSONObject item = items.optJSONObject(i);
                        VoiceInfo voice = parseVoice(item);
                        if (voice != null) voices.add(voice);
                    }
                    String token = root.optString("nextPageToken",
                            root.optString("next_page_token", ""));
                    Page page = new Page(voices, token);
                    MAIN.post(() -> listener.onLoaded(page));
                } catch (Exception ignored) {
                    MAIN.post(() -> listener.onError(0));
                }
            }
        });
    }

    private static void addQuery(Uri.Builder url, String key, String value) {
        if (value == null || value.trim().isEmpty()) return;
        url.appendQueryParameter(key, value.trim());
    }

    private static VoiceInfo parseVoice(JSONObject item) {
        if (item == null) return null;
        String name = firstNonEmpty(item.optString("id", ""),
                item.optString("voiceName", ""), item.optString("voice_name", ""),
                item.optString("name", ""));
        int slash = name.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < name.length()) name = name.substring(slash + 1);
        if (!VoiceCatalog.isValidVoiceName(name)) return null;
        String displayName = firstNonEmpty(item.optString("displayName", ""),
                item.optString("display_name", ""), name);
        return new VoiceInfo(name, displayName,
                firstNonEmpty(item.optString("gender", ""), "neutral"),
                firstNonEmpty(item.optString("languageCode", ""),
                        item.optString("language_code", "")),
                item.optString("accent", ""), item.optString("pitch", ""),
                item.optString("description", ""));
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        return "";
    }
}
