package com.crewpocket.helper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Developer-facing, sanitized view of Plan A Direct Live diagnostics. */
public class AgentInspectorActivity extends Activity {
    private TextView reportView;
    private boolean recentTasksMode;

    private int dp(float value) {
        return CrewTheme.dp(this, value);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(CrewTheme.BG_PRIMARY);
            getWindow().setNavigationBarColor(CrewTheme.BG_PRIMARY);
        }

        recentTasksMode = getIntent().getBooleanExtra("crew.show_recent_tasks", false);
        if (recentTasksMode) {
            renderRecentTasks();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(CrewTheme.BG_PRIMARY);
        root.setPadding(dp(18), dp(18), dp(18), dp(18));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("Agent Diagnostics");
        title.setTextSize(22);
        title.setTextColor(CrewTheme.TEXT_PRIMARY);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(I18n.get(
                this,
                "Direct Live 執行紀錄與連線效能 · Developer diagnostics",
                "Direct Live execution trace & latency · Developer diagnostics"));
        subtitle.setTextSize(11);
        subtitle.setTextColor(CrewTheme.TEXT_SECONDARY);
        subtitle.setPadding(0, dp(2), 0, 0);
        titleCol.addView(subtitle);

        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button close = smallButton(I18n.get(this, "關閉", "Close"));
        close.setOnClickListener(v -> finish());
        header.addView(close, new LinearLayout.LayoutParams(dp(68), dp(42)));
        root.addView(header);

        TextView privacy = new TextView(this);
        privacy.setText(I18n.get(
                this,
                "只記錄本進程的去識別化工具名稱、耗時與連線延遲；不保存對話、搜尋內容、密碼或 API Key。",
                "Records only sanitized tool names, durations, and connection latency in RAM; never stores conversations, queries, credentials, or API keys."));
        privacy.setTextSize(11);
        privacy.setTextColor(CrewTheme.TEXT_SECONDARY);
        privacy.setPadding(0, dp(10), 0, dp(10));
        root.addView(privacy);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        reportView = new TextView(this);
        reportView.setTextSize(11.5f);
        reportView.setTypeface(Typeface.MONOSPACE);
        reportView.setTextColor(Color.parseColor("#E4E4E7"));
        reportView.setTextIsSelectable(true);
        reportView.setPadding(dp(14), dp(14), dp(14), dp(14));

        GradientDrawable reportBg = CrewTheme.createCard(
                this,
                Color.parseColor("#FF242426"),
                Color.parseColor("#52525B"),
                16);
        reportView.setBackground(reportBg);

        scroll.addView(reportView, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button debugLab = smallButton("");
        updateDebugLabLabel(debugLab);
        LinearLayout.LayoutParams debugLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        debugLp.setMargins(dp(3), dp(10), dp(3), 0);
        debugLab.setOnClickListener(v -> {
            boolean on = !getSharedPreferences(
                    "crew_debug_lab", Context.MODE_PRIVATE)
                    .getBoolean("enabled", false);
            getSharedPreferences("crew_debug_lab", Context.MODE_PRIVATE)
                    .edit().putBoolean("enabled", on).apply();
            CrewDebugTrace.setEnabled(on);
            if (!on) {
                CrewDebugShareProvider.targetFile(this).delete();
            }
            updateDebugLabLabel(debugLab);
            refreshReport();
        });
        root.addView(debugLab, debugLp);

        Button exportDebug = smallButton(I18n.get(
                this, "匯出 Debug ZIP（手動分享）", "Export Debug ZIP (share manually)"));
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        exportLp.setMargins(dp(3), dp(8), dp(3), 0);
        exportDebug.setOnClickListener(v -> exportDebugBundle(exportDebug));
        root.addView(exportDebug, exportLp);

        Button voiceDebug = smallButton("");
        updateVoiceDebugLabel(voiceDebug);
        LinearLayout.LayoutParams voiceDebugLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        voiceDebugLp.setMargins(dp(3), dp(8), dp(3), 0);
        voiceDebug.setOnClickListener(v -> {
            VoiceDebugTrace.setEnabled(
                    AgentInspectorActivity.this,
                    !VoiceDebugTrace.enabled(AgentInspectorActivity.this));
            updateVoiceDebugLabel(voiceDebug);
            refreshReport();
        });
        root.addView(voiceDebug, voiceDebugLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);

        Button refresh = smallButton(I18n.get(this, "重新整理", "Refresh"));
        refresh.setOnClickListener(v -> refreshReport());

        Button copy = smallButton(I18n.get(this, "複製報告", "Copy report"));
        copy.setOnClickListener(v -> copyReport());

        Button clear = smallButton(I18n.get(this, "清除診斷", "Clear diagnostics"));
        clear.setTextColor(Color.parseColor("#FDA4AF"));
        clear.setOnClickListener(v -> {
            DirectLiveAgentExecutor.clearTrace();
            if (CrewDebugTrace.enabled()) CrewDebugTrace.startSession();
            CrewDebugShareProvider.targetFile(this).delete();
            VoiceDebugTrace.clear();
            refreshReport();
            Toast.makeText(
                    AgentInspectorActivity.this,
                    I18n.get(AgentInspectorActivity.this, "診斷紀錄已清除", "Diagnostics cleared"),
                    Toast.LENGTH_SHORT).show();
        });

        actions.addView(refresh, actionLp());
        actions.addView(copy, actionLp());
        actions.addView(clear, actionLp());
        root.addView(actions);

        setContentView(root);
        refreshReport();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshReport();
    }

    private void updateDebugLabLabel(Button button) {
        boolean on = getSharedPreferences(
                "crew_debug_lab", Context.MODE_PRIVATE)
                .getBoolean("enabled", false);
        button.setText(on
                ? I18n.get(this, "Debug Lab：開啟（點擊停止並清除）",
                        "Debug Lab: ON (tap to stop and clear)")
                : I18n.get(this, "Debug Lab：關閉（點擊開始記錄）",
                        "Debug Lab: OFF (tap to start)"));
    }

    private void exportDebugBundle(Button button) {
        CrewDebugTrace.Snapshot snapshot = CrewDebugTrace.snapshot();
        if (!snapshot.enabled || snapshot.startedAt <= 0L) {
            Toast.makeText(this,
                    I18n.get(this, "請先開啟 Debug Lab 再重現問題",
                            "Enable Debug Lab and reproduce the issue first"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        button.setEnabled(false);
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                String version = getPackageManager()
                        .getPackageInfo(getPackageName(), 0).versionName;
                CrewDebugBundle.write(
                        CrewDebugShareProvider.targetFile(app),
                        snapshot, version, LivePipelineDiagnostic.report());
                runOnUiThread(() -> {
                    button.setEnabled(true);
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("application/zip");
                    send.putExtra(Intent.EXTRA_STREAM,
                            CrewDebugShareProvider.SHARE_URI);
                    send.setClipData(ClipData.newUri(
                            getContentResolver(), "Crew Debug Lab",
                            CrewDebugShareProvider.SHARE_URI));
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send,
                            I18n.get(this, "分享診斷 ZIP", "Share debug ZIP")));
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    button.setEnabled(true);
                    Toast.makeText(this,
                            I18n.get(this, "診斷 ZIP 產生失敗",
                                    "Debug ZIP export failed"),
                            Toast.LENGTH_LONG).show();
                });
            }
        }, "CrewDebugLabExport").start();
    }

    private void updateVoiceDebugLabel(Button button) {
        boolean on = VoiceDebugTrace.enabled(this);
        button.setText(on
                ? I18n.get(this, "語音診斷：開啟（點擊關閉並清除）",
                        "Voice Debug: ON (tap to disable and clear)")
                : I18n.get(this, "語音診斷：關閉（點擊暫時開啟）",
                        "Voice Debug: OFF (tap to enable)"));
    }

    private String buildFullReport() {
        LiveModelSelection.Config selected = LiveModelSelection.resolve(
                AppConfig.getLiveModelId(this));
        return CrewDebugTrace.snapshot().summary()
                + "\nGemini Live selected (next session): " + selected.model
                + " · thinking=" + (selected.usesThinking()
                        ? selected.thinkingLevel : "OFF")
                + "\nLast Live setup requested (current process): "
                + LiveModelSelection.lastRequestedSetupSummary()
                + "\n\n────────────────────\n\n"
                + DirectLiveAgentExecutor.buildReport()
                + "\n\n────────────────────\n\n"
                + LivePipelineDiagnostic.report()
                + "\n\n────────────────────\n\n"
                + PerformanceMetrics.buildReport()
                + "\n\n────────────────────\n\n"
                + VoiceDebugTrace.report(this);
    }

    private void renderRecentTasks() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(CrewTheme.BG_PRIMARY);
        root.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView title = new TextView(this);
        title.setText(I18n.get(this, "最近任務", "Recent tasks"));
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(CrewTheme.TEXT_PRIMARY);
        root.addView(title);
        TextView note = new TextView(this);
        note.setText(I18n.get(this, "最後一筆任務與最近操作 · 僅本機診斷摘要",
                "Latest task and recent activity · local diagnostic summary only"));
        note.setTextColor(CrewTheme.TEXT_SECONDARY);
        note.setTextSize(14);
        note.setPadding(0, dp(6), 0, dp(14));
        root.addView(note);
        ScrollView scroll = new ScrollView(this);
        reportView = new TextView(this);
        reportView.setTextColor(CrewTheme.TEXT_PRIMARY);
        reportView.setTextSize(15);
        reportView.setLineSpacing(dp(5), 1.08f);
        reportView.setPadding(dp(16), dp(16), dp(16), dp(16));
        reportView.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 16));
        scroll.addView(reportView);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button details = smallButton(I18n.get(this, "進階診斷", "Advanced diagnostics"));
        details.setOnClickListener(v -> startActivity(new Intent(this, AgentInspectorActivity.class)));
        root.addView(details, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        LinearLayout actions = new LinearLayout(this);
        Button refresh = smallButton(I18n.get(this, "重新整理", "Refresh"));
        refresh.setOnClickListener(v -> refreshReport());
        actions.addView(refresh, actionLp());
        Button close = smallButton(I18n.get(this, "返回", "Back"));
        close.setOnClickListener(v -> finish());
        actions.addView(close, actionLp());
        root.addView(actions);
        setContentView(root);
        refreshReport();
    }

    private void refreshReport() {
        if (reportView != null) reportView.setText(recentTasksMode
                ? AgentInspectorStore.buildRecentTaskSummary(this) : buildFullReport());
    }

    private void copyReport() {
        String report = buildFullReport();
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(
                    ClipData.newPlainText("Crew Helper Diagnostics", report));
            Toast.makeText(
                    this,
                    I18n.get(this, "診斷報告已複製", "Diagnostics copied"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout.LayoutParams actionLp() {
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        return lp;
    }

    private Button smallButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(CrewTheme.TEXT_PRIMARY);
        button.setPadding(dp(5), 0, dp(5), 0);
        button.setBackground(CrewTheme.createCard(
                this,
                CrewTheme.BG_SURFACE,
                CrewTheme.BORDER_SUBTLE,
                12));
        return button;
    }
}
