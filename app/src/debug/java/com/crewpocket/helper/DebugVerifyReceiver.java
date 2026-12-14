package com.crewpocket.helper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;

/**
 * Debug-only (coachtest) BroadcastReceiver for automated ADB end-to-end
 * verification. Excluded from release builds via the debug source set.
 *
 * Usage:
 *   adb shell am broadcast -a com.crewpocket.helper.DEBUG_VERIFY \
 *       -p com.crewpocket.helper.coachtest \
 *       --es text_b64 "$(printf '打開 Apple Music 播鄧紫棋' | base64 -w0)" \
 *       --el auto_stop_ms 20000
 *   adb shell am broadcast -a com.crewpocket.helper.DEBUG_VERIFY \
 *       -p com.crewpocket.helper.coachtest --es cmd stop
 */
public final class DebugVerifyReceiver extends BroadcastReceiver {
    private static final String TAG = "CrewDebugVerify";
    public static final String ACTION = "com.crewpocket.helper.DEBUG_VERIFY";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ACTION.equals(intent.getAction())) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        String cmd = intent.getStringExtra("cmd");
        if ("stop".equalsIgnoreCase(cmd)) {
            Log.i(TAG, "STOP requested via debug broadcast");
            NativeLiveService.stop(appContext);
            return;
        }

        String text = intent.getStringExtra("text");
        String b64 = intent.getStringExtra("text_b64");
        if (b64 != null && !b64.trim().isEmpty()) {
            try {
                byte[] decoded = Base64.decode(b64.trim(), Base64.DEFAULT);
                text = new String(decoded, StandardCharsets.UTF_8);
            } catch (Exception e) {
                Log.w(TAG, "Failed to decode text_b64: " + e.getMessage());
                return;
            }
        }
        if (text == null || text.trim().isEmpty()) {
            Log.w(TAG, "Ignored debug broadcast with empty text");
            return;
        }
        final String finalText = text.trim();
        final long autoStopMs = Math.max(0L, intent.getLongExtra("auto_stop_ms", 0L));

        if (!NativeLiveService.isActive()) {
            Log.i(TAG, "Starting NativeLiveService for debug verification");
            NativeLiveService.start(appContext);
        }

        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                long deadline = System.currentTimeMillis() + 10_000L;
                boolean sent = false;
                while (System.currentTimeMillis() < deadline) {
                    if (NativeLiveService.sendDebugText(finalText)) {
                        sent = true;
                        break;
                    }
                    Thread.sleep(250L);
                }
                Log.i(TAG, sent
                        ? "SENT text_len=" + finalText.length() + " auto_stop_ms=" + autoStopMs
                        : "TIMEOUT waiting for Live connection");
                if (sent && autoStopMs > 0L) {
                    Thread.sleep(autoStopMs);
                    NativeLiveService.stop(appContext);
                    Log.i(TAG, "AUTO_STOPPED after " + autoStopMs + "ms");
                }
            } catch (Exception e) {
                Log.w(TAG, "Debug verification thread error: " + e.getMessage());
            } finally {
                pending.finish();
            }
        }, "crew-debug-verify").start();
    }
}
