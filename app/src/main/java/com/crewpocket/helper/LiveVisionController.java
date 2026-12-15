package com.crewpocket.helper;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;

/**
 * 0106: low-level visual transport/crop state extracted from NativeGeminiLiveClient.
 *
 * This class deliberately owns only image encoding, selected-region cropping and
 * the coordinate-space dimensions of the latest full-screen frame. It does not
 * decide when to observe, tap, retry, or finish an Agent task.
 */
final class LiveVisionController {
    interface Sender {
        boolean send(String payload);
    }

    // Keep full-screen vision frames lightweight (~35-45 KB) for low-latency
    // Gemini 4 Live WebSocket delivery while keeping text and SoM badges crisp.
    private static final int MAX_VISION_EDGE = 768;

    private final Sender sender;
    private final ContextPayloadAudit payloadAudit;
    private volatile int lastVisionWidth = 1;
    private volatile int lastVisionHeight = 1;
    private volatile int lastScreenWidth = 1;
    private volatile int lastScreenHeight = 1;

    LiveVisionController(Sender sender) {
        this(sender, null);
    }

    LiveVisionController(
            Sender sender,
            ContextPayloadAudit payloadAudit) {
        this.sender = sender;
        this.payloadAudit = payloadAudit;
    }

    int lastVisionWidth() { return lastVisionWidth; }
    int lastVisionHeight() { return lastVisionHeight; }
    int lastScreenWidth() { return lastScreenWidth; }
    int lastScreenHeight() { return lastScreenHeight; }

    boolean sendJpegBytes(byte[] jpegBytes) throws Exception {
        if (jpegBytes == null || jpegBytes.length == 0) return false;
        JSONObject video = new JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", Base64.encodeToString(jpegBytes, Base64.NO_WRAP));
        return sendVideo(video, "camera_jpeg", jpegBytes.length);
    }

    boolean sendImageFile(String path, boolean isScreenFrame) throws Exception {
        Bitmap bitmap = BitmapFactory.decodeFile(path);
        if (bitmap == null) return false;
        int sourceWidth = bitmap.getWidth();
        int sourceHeight = bitmap.getHeight();
        int maxEdge = MAX_VISION_EDGE;
        if (Math.max(bitmap.getWidth(), bitmap.getHeight()) > maxEdge) {
            float scale = maxEdge / (float) Math.max(bitmap.getWidth(), bitmap.getHeight());
            Bitmap scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    Math.round(bitmap.getWidth() * scale),
                    Math.round(bitmap.getHeight() * scale),
                    true);
            bitmap.recycle();
            bitmap = scaled;
        }
        lastVisionWidth = bitmap.getWidth();
        lastVisionHeight = bitmap.getHeight();
        if (isScreenFrame) {
            lastScreenWidth = sourceWidth;
            lastScreenHeight = sourceHeight;
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 60, output);
        } finally {
            bitmap.recycle();
        }
        byte[] jpeg = output.toByteArray();
        JSONObject video = new JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP));
        return sendVideo(
                video,
                isScreenFrame ? "screen_jpeg" : "camera_frame_jpeg",
                jpeg.length);
    }

    /**
     * Render Set-of-Mark numbered bounding boxes for competing candidates onto
     * a fresh screen capture so Gemini 4 can visually disambiguate and pick
     * the exact element_id without guessing coordinates or interrupting the user.
     */
    boolean sendAnnotatedScreenFile(
            String path,
            JSONArray candidates,
            int screenWidth,
            int screenHeight) throws Exception {
        if (candidates == null || candidates.length() == 0) {
            return sendImageFile(path, true);
        }
        Bitmap decoded = BitmapFactory.decodeFile(path);
        if (decoded == null) return false;
        int sourceWidth = decoded.getWidth();
        int sourceHeight = decoded.getHeight();
        int maxEdge = MAX_VISION_EDGE;
        Bitmap scaled;
        if (Math.max(sourceWidth, sourceHeight) > maxEdge) {
            float scale = maxEdge / (float) Math.max(sourceWidth, sourceHeight);
            scaled = Bitmap.createScaledBitmap(
                    decoded,
                    Math.round(sourceWidth * scale),
                    Math.round(sourceHeight * scale),
                    true);
            decoded.recycle();
        } else {
            scaled = decoded;
        }

        Bitmap mutable = scaled.isMutable()
                ? scaled
                : scaled.copy(Bitmap.Config.ARGB_8888, true);
        if (mutable != scaled) {
            scaled.recycle();
        }
        if (mutable == null) return false;

        int imgW = mutable.getWidth();
        int imgH = mutable.getHeight();
        lastVisionWidth = imgW;
        lastVisionHeight = imgH;
        lastScreenWidth = screenWidth > 1 ? screenWidth : sourceWidth;
        lastScreenHeight = screenHeight > 1 ? screenHeight : sourceHeight;

        float sx = imgW / (float) Math.max(1, lastScreenWidth);
        float sy = imgH / (float) Math.max(1, lastScreenHeight);

        try {
            Canvas canvas = new Canvas(mutable);
            Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            boxPaint.setStyle(Paint.Style.STROKE);
            boxPaint.setStrokeWidth(Math.max(3f, imgW * 0.0045f));
            boxPaint.setColor(Color.rgb(45, 212, 191)); // CrewTheme TEAL_400

            Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeBg.setStyle(Paint.Style.FILL);
            badgeBg.setColor(Color.argb(235, 15, 23, 42));

            Paint badgeBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeBorder.setStyle(Paint.Style.STROKE);
            badgeBorder.setStrokeWidth(Math.max(2f, imgW * 0.003f));
            badgeBorder.setColor(Color.rgb(45, 212, 191));

            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(Color.WHITE);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            float textSize = Math.max(24f, imgW * 0.032f);
            textPaint.setTextSize(textSize);

            int maxMarks = Math.min(40, candidates.length());
            for (int i = 0; i < maxMarks; i++) {
                JSONObject cand = candidates.optJSONObject(i);
                if (cand == null) continue;
                JSONObject bounds = cand.optJSONObject("bounds");
                if (bounds == null) continue;
                float left = clamp(Math.round(bounds.optInt("left", 0) * sx), 0, imgW - 2);
                float top = clamp(Math.round(bounds.optInt("top", 0) * sy), 0, imgH - 2);
                float right = clamp(Math.round(bounds.optInt("right", 0) * sx), (int) left + 2, imgW);
                float bottom = clamp(Math.round(bounds.optInt("bottom", 0) * sy), (int) top + 2, imgH);
                if (right - left < 4 || bottom - top < 4) continue;

                RectF box = new RectF(left, top, right, bottom);
                canvas.drawRoundRect(box, 8f, 8f, boxPaint);

                int idx = cand.optInt("index", i + 1);
                String tag = "#" + idx;
                float padX = textSize * 0.35f;
                float padY = textSize * 0.22f;
                float textW = textPaint.measureText(tag);
                float badgeW = textW + padX * 2f;
                float badgeH = textSize + padY * 2f;
                float bx = Math.max(2f, Math.min(left, imgW - badgeW - 2f));
                float by = top - badgeH - 2f;
                if (by < 2f) by = Math.min(top + 2f, imgH - badgeH - 2f);

                RectF badge = new RectF(bx, by, bx + badgeW, by + badgeH);
                canvas.drawRoundRect(badge, 8f, 8f, badgeBg);
                canvas.drawRoundRect(badge, 8f, 8f, badgeBorder);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float baseline = badge.centerY() - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(tag, bx + padX, baseline, textPaint);
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            mutable.compress(Bitmap.CompressFormat.JPEG, 62, output);
            byte[] jpeg = output.toByteArray();
            JSONObject video = new JSONObject()
                    .put("mimeType", "image/jpeg")
                    .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP));
            return sendVideo(video, "screen_som_jpeg", jpeg.length);
        } finally {
            mutable.recycle();
        }
    }

    boolean sendSelectedRegionSnapshot(SelectedRegionContext selected) throws Exception {
        String path = selected.snapshotPath == null ? "" : selected.snapshotPath.trim();
        if (path.isEmpty() || !new File(path).isFile()) {
            throw new Exception("selected-region frozen snapshot missing");
        }

        Bitmap full = BitmapFactory.decodeFile(path);
        if (full == null) {
            throw new Exception("selected-region screenshot decode failed");
        }

        Bitmap crop;
        try {
            int imageWidth = full.getWidth();
            int imageHeight = full.getHeight();
            float sx = imageWidth / (float) Math.max(1, selected.screenWidth);
            float sy = imageHeight / (float) Math.max(1, selected.screenHeight);

            int left = clamp(Math.round(selected.bounds.left * sx), 0, Math.max(0, imageWidth - 1));
            int top = clamp(Math.round(selected.bounds.top * sy), 0, Math.max(0, imageHeight - 1));
            int right = clamp(Math.round(selected.bounds.right * sx), left + 1, imageWidth);
            int bottom = clamp(Math.round(selected.bounds.bottom * sy), top + 1, imageHeight);

            int padX = Math.max(4, Math.round((right - left) * 0.04f));
            int padY = Math.max(4, Math.round((bottom - top) * 0.04f));
            left = Math.max(0, left - padX);
            top = Math.max(0, top - padY);
            right = Math.min(imageWidth, right + padX);
            bottom = Math.min(imageHeight, bottom + padY);

            crop = Bitmap.createBitmap(
                    full,
                    left,
                    top,
                    Math.max(1, right - left),
                    Math.max(1, bottom - top));
        } finally {
            full.recycle();
        }

        return sendContextBitmapWithoutCoordinates(crop);
    }

    private boolean sendContextBitmapWithoutCoordinates(Bitmap bitmap) throws Exception {
        if (bitmap == null) return false;
        int maxEdge = MAX_VISION_EDGE;
        if (Math.max(bitmap.getWidth(), bitmap.getHeight()) > maxEdge) {
            float scale = maxEdge / (float) Math.max(bitmap.getWidth(), bitmap.getHeight());
            Bitmap scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    Math.max(1, Math.round(bitmap.getWidth() * scale)),
                    Math.max(1, Math.round(bitmap.getHeight() * scale)),
                    true);
            bitmap.recycle();
            bitmap = scaled;
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output);
        } finally {
            bitmap.recycle();
        }
        byte[] jpeg = output.toByteArray();
        JSONObject video = new JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP));
        return sendVideo(video, "selected_region_jpeg", jpeg.length);
    }

    private boolean sendVideo(
            JSONObject video,
            String source,
            int rawBytes) throws Exception {
        if (sender == null) return false;
        String payload = new JSONObject()
                .put("realtimeInput", new JSONObject().put("video", video))
                .toString();
        if (payloadAudit != null) {
            payloadAudit.logVision(
                    source,
                    rawBytes,
                    ContextPayloadBudget.utf8Bytes(payload));
        }
        return sender.send(payload);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }
}
