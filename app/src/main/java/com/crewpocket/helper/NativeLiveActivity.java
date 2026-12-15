package com.crewpocket.helper;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** In-app controls for the same service-owned assistant when the bubble is hidden. */
public class NativeLiveActivity extends Activity implements NativeLiveService.RuntimeStateListener {
    private static final int REQUEST_RECORD_AUDIO = 301;
    private EditText textInput;
    private TextView geminiKeyStatusText;
    private Button geminiKeySettingsButton;
    private boolean waitingForGeminiKeySettings = false;
    private TextView statusDot;
    private TextView statusText;
    private TextView transcript;
    private Button callButton;
    private Button textSendButton;
    private Button interruptionButton;
    private Button awakeButton;
    private Button cameraButton;
    private Button screenButton;
    private Button micButton;
    private Button noiseButton;
    private Button toneButton;
    private Button rolePresetButton;
    private Button outputButton;
    private Button promptButton;
    private SeekBar noiseSlider;
    private SeekBar interruptionSlider;
    private SeekBar agentStepsSlider;
    private TextView noiseLevelText;
    private TextView interruptionLevelText;
    private TextView agentStepsText;
    private Button stopAgentButton;
    private TextView microphoneMeterText;
    private Button diagnosticButton;
    private TextView diagnosticText;
    private double lastMicDbfs = -96d;
    private boolean observedMicSend = false;
    private long lastMicMeterAt = 0L;
    private final Handler handler = new Handler();

    private NativeGeminiLiveClient liveClient() {
        return NativeLiveService.clientForControls();
    }

    private int dp(float val) {
        return CrewTheme.dp(this, val);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);

        // 🌌 Immersive Dark Bar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(CrewTheme.BG_PRIMARY);
            getWindow().setNavigationBarColor(CrewTheme.BG_PRIMARY);
        }
        getWindow().getDecorView().setBackgroundColor(CrewTheme.BG_PRIMARY);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(CrewTheme.BG_PRIMARY);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(32), dp(20), dp(32));
        root.setBackgroundColor(CrewTheme.BG_PRIMARY);
        scroll.addView(root);

        // ── 1. Header with Back Navigation ──
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView backBtn = new TextView(this);
        backBtn.setText(I18n.get(this, "‹ 收合", "‹ Minimize"));
        backBtn.setTextSize(14);
        backBtn.setTextColor(CrewTheme.INDIGO_400);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setPadding(0, 0, dp(12), 0);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        headerRow.addView(backBtn);

        TextView title = new TextView(this);
        title.setText(I18n.get(this, "Crew 助理", "Crew Assistant"));
        title.setTextSize(18);
        title.setTextColor(CrewTheme.TEXT_PRIMARY);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(title);

        root.addView(headerRow);

        TextView note = new TextView(this);
        note.setText(I18n.get(this, "直接說出你想做的事，收合不會中斷通話。", "Tell Crew what you want to do. Minimizing keeps the call active."));
        note.setTextSize(11);
        note.setTextColor(CrewTheme.TEXT_SECONDARY);
        note.setPadding(0, dp(4), 0, dp(18));
        root.addView(note);

        // ── 2. Status Badge Card ──
        LinearLayout statusBadge = new LinearLayout(this);
        statusBadge.setOrientation(LinearLayout.HORIZONTAL);
        statusBadge.setGravity(Gravity.CENTER_VERTICAL);
        statusBadge.setPadding(dp(14), dp(10), dp(14), dp(10));
        statusBadge.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 12));

        statusDot = new TextView(this);
        statusDot.setText("●");
        statusDot.setTextSize(12);
        statusDot.setTextColor(CrewTheme.EMERALD_400);
        statusDot.setPadding(0, 0, dp(8), 0);
        statusBadge.addView(statusDot);

        statusText = new TextView(this);
        statusText.setText(I18n.get(this, "待命就緒", "Ready"));
        statusText.setTextSize(12);
        statusText.setTextColor(CrewTheme.TEXT_PRIMARY);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusBadge.addView(statusText);

        root.addView(statusBadge);

        // ── 2b. Compact connection readiness ──
        LinearLayout connectionRow = new LinearLayout(this);
        connectionRow.setOrientation(LinearLayout.HORIZONTAL);
        connectionRow.setGravity(Gravity.CENTER_VERTICAL);
        connectionRow.setPadding(dp(12), dp(8), dp(8), dp(8));
        connectionRow.setBackground(CrewTheme.createCard(
                this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 12));
        LinearLayout.LayoutParams connectionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        connectionLp.setMargins(0, dp(10), 0, 0);
        connectionRow.setLayoutParams(connectionLp);

        geminiKeyStatusText = new TextView(this);
        geminiKeyStatusText.setTextSize(11);
        geminiKeyStatusText.setTextColor(CrewTheme.TEXT_SECONDARY);
        geminiKeyStatusText.setGravity(Gravity.CENTER_VERTICAL);
        connectionRow.addView(geminiKeyStatusText, new LinearLayout.LayoutParams(
                0, dp(38), 1f));

        geminiKeySettingsButton = new Button(this);
        geminiKeySettingsButton.setAllCaps(false);
        geminiKeySettingsButton.setTextSize(10.5f);
        geminiKeySettingsButton.setTextColor(CrewTheme.TEXT_PRIMARY);
        geminiKeySettingsButton.setMinHeight(0);
        geminiKeySettingsButton.setMinimumHeight(0);
        geminiKeySettingsButton.setBackground(CrewTheme.createCard(
                this, CrewTheme.BG_ELEVATED, CrewTheme.BORDER_INDIGO, 9));
        geminiKeySettingsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openGeminiKeySettings(false);
            }
        });
        connectionRow.addView(geminiKeySettingsButton, new LinearLayout.LayoutParams(
                dp(110), dp(36)));

        root.addView(connectionRow);
        refreshGeminiKeyUi();

        // ── 4. Main Call Action Button ──
        callButton = new Button(this);
        callButton.setText(I18n.get(this, "開始對話", "Start conversation"));
        callButton.setTextSize(14);
        callButton.setTextColor(Color.WHITE);
        callButton.setTypeface(Typeface.DEFAULT_BOLD);
        updateCallButtonUi(NativeLiveService.isCallRequested());

        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        buttonLp.setMargins(0, dp(14), 0, 0);
        root.addView(callButton, buttonLp);

        // ── 5. Shared Assistant Control Dock ──
        // Mirrors the expanded floating assistant so both entry points expose the same actions.
        LinearLayout controlCard = new LinearLayout(this);
        controlCard.setOrientation(LinearLayout.VERTICAL);
        controlCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        controlCard.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_INDIGO, 16));
        LinearLayout.LayoutParams controlLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        controlLp.setMargins(0, dp(12), 0, 0);
        controlCard.setLayoutParams(controlLp);

        LinearLayout controlHeader = new LinearLayout(this);
        controlHeader.setOrientation(LinearLayout.HORIZONTAL);
        controlHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView controlTitle = new TextView(this);
        controlTitle.setText(I18n.get(this, "即時控制", "Live Controls"));
        controlTitle.setTextSize(12);
        controlTitle.setTypeface(Typeface.DEFAULT_BOLD);
        controlTitle.setTextColor(CrewTheme.TEAL_300);
        controlHeader.addView(controlTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        controlCard.addView(controlHeader);

        LinearLayout advancedControls = new LinearLayout(this);
        advancedControls.setOrientation(LinearLayout.VERTICAL);
        advancedControls.setVisibility(View.GONE);

        LinearLayout controlActions = new LinearLayout(this);
        controlActions.setOrientation(LinearLayout.HORIZONTAL);
        controlActions.setGravity(Gravity.CENTER_VERTICAL);
        controlActions.setClipChildren(false);
        controlActions.setClipToPadding(false);
        interruptionButton = makeControlButton();
        awakeButton = makeControlButton();
        noiseButton = makeControlButton();
        LinearLayout.LayoutParams interruptionLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        interruptionLp.setMargins(0, 0, 0, 0);
        controlActions.addView(interruptionButton, interruptionLp);
        LinearLayout.LayoutParams awakeLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        awakeLp.setMargins(dp(6), 0, 0, 0);
        controlActions.addView(awakeButton, awakeLp);
        LinearLayout.LayoutParams noiseLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        noiseLp.setMargins(dp(6), 0, 0, 0);
        controlActions.addView(noiseButton, noiseLp);
        LinearLayout.LayoutParams controlActionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        controlActionsLp.setMargins(0, dp(8), 0, dp(10));
        advancedControls.addView(controlActions, controlActionsLp);

        outputButton = makeControlButton();
        outputButton.setTextSize(11);
        LinearLayout.LayoutParams outputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        outputLp.setMargins(0, 0, 0, dp(10));
        advancedControls.addView(outputButton, outputLp);

        LinearLayout noiseRow = new LinearLayout(this);
        noiseRow.setOrientation(LinearLayout.HORIZONTAL);
        noiseRow.setGravity(Gravity.CENTER_VERTICAL);
        noiseRow.setPadding(0, dp(8), 0, 0);
        TextView noiseLabel = new TextView(this);
        noiseLabel.setText(I18n.get(this, "雜音防打斷", "Noise guard"));
        noiseLabel.setTextSize(10);
        noiseLabel.setTextColor(CrewTheme.TEXT_SECONDARY);
        noiseRow.addView(noiseLabel, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT));
        noiseSlider = new SeekBar(this);
        noiseSlider.setMax(100);
        noiseSlider.setProgress(AppConfig.getNoiseSuppression(this));
        noiseSlider.setContentDescription(I18n.get(this, "雜音防打斷：左側較快可插話，右側會過濾更多短暫環境雜音", "Noise guard: left interrupts sooner; right filters more brief ambient noise"));
        noiseRow.addView(noiseSlider, new LinearLayout.LayoutParams(0, dp(36), 1f));
        noiseLevelText = new TextView(this);
        noiseLevelText.setTextSize(10);
        noiseLevelText.setTextColor(CrewTheme.TEAL_300);
        noiseLevelText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        noiseRow.addView(noiseLevelText, new LinearLayout.LayoutParams(dp(34), dp(36)));
        advancedControls.addView(noiseRow);

        LinearLayout interruptionRow = new LinearLayout(this);
        interruptionRow.setOrientation(LinearLayout.HORIZONTAL);
        interruptionRow.setGravity(Gravity.CENTER_VERTICAL);
        interruptionRow.setPadding(0, dp(6), 0, 0);
        TextView interruptionLabel = new TextView(this);
        interruptionLabel.setText(I18n.get(this, "插話靈敏度", "Barge-in"));
        interruptionLabel.setTextSize(10);
        interruptionLabel.setTextColor(CrewTheme.TEXT_SECONDARY);
        interruptionRow.addView(interruptionLabel, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT));
        interruptionSlider = new SeekBar(this);
        interruptionSlider.setMax(100);
        interruptionSlider.setProgress(AppConfig.getInterruptionSensitivity(this));
        interruptionSlider.setContentDescription(I18n.get(this, "插話靈敏度：左側較不易打斷，右側較容易以人聲打斷", "Barge-in sensitivity: left resists interruption; right interrupts sooner"));
        interruptionRow.addView(interruptionSlider, new LinearLayout.LayoutParams(0, dp(36), 1f));
        interruptionLevelText = new TextView(this);
        interruptionLevelText.setTextSize(10);
        interruptionLevelText.setTextColor(CrewTheme.INDIGO_400);
        interruptionLevelText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        interruptionRow.addView(interruptionLevelText, new LinearLayout.LayoutParams(dp(34), dp(36)));
        advancedControls.addView(interruptionRow);

        LinearLayout agentRow = new LinearLayout(this);
        agentRow.setOrientation(LinearLayout.HORIZONTAL);
        agentRow.setGravity(Gravity.CENTER_VERTICAL);
        agentRow.setPadding(0, dp(6), 0, 0);
        TextView agentLabel = new TextView(this);
        agentLabel.setText(I18n.get(this, "自動步數", "Agent steps"));
        agentLabel.setTextSize(10);
        agentLabel.setTextColor(CrewTheme.TEXT_SECONDARY);
        agentRow.addView(agentLabel, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT));
        agentStepsSlider = new SeekBar(this);
        agentStepsSlider.setMax(99);
        agentStepsSlider.setProgress(AppConfig.getAgentMaxSteps(this) - 1);
        agentStepsSlider.setContentDescription(I18n.get(this, "Agent 自動執行步數，範圍 1 到 100", "Agent automatic execution steps, 1 to 100"));
        agentRow.addView(agentStepsSlider, new LinearLayout.LayoutParams(0, dp(36), 1f));
        agentStepsText = new TextView(this);
        agentStepsText.setTextSize(10);
        agentStepsText.setTextColor(CrewTheme.CYAN_400);
        agentStepsText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        agentRow.addView(agentStepsText, new LinearLayout.LayoutParams(dp(40), dp(36)));
        advancedControls.addView(agentRow);

        stopAgentButton = makeControlButton();
        stopAgentButton.setText(I18n.get(this, "■ 停止任務", "■ Stop task"));
        stopAgentButton.setTextSize(11);
        stopAgentButton.setTextColor(CrewTheme.ROSE_400);
        setButtonCard(stopAgentButton, Color.parseColor("#450A0A"), CrewTheme.ROSE_500, 10);
        LinearLayout.LayoutParams stopAgentLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        stopAgentLp.setMargins(0, dp(6), 0, 0);
        controlCard.addView(stopAgentButton, stopAgentLp);

        microphoneMeterText = new TextView(this);
        microphoneMeterText.setText(I18n.get(this, "收音：等待通話開始", "Mic: waiting for call"));
        microphoneMeterText.setTextSize(10);
        microphoneMeterText.setTextColor(CrewTheme.TEXT_MUTED);
        microphoneMeterText.setPadding(0, dp(2), 0, 0);
        advancedControls.addView(microphoneMeterText);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setPadding(0, dp(10), 0, 0);
        cameraButton = makeControlButton();
        screenButton = makeControlButton();
        micButton = makeControlButton();
        actionRow.addView(cameraButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        LinearLayout.LayoutParams screenLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        screenLp.setMargins(dp(6), 0, dp(6), 0);
        actionRow.addView(screenButton, screenLp);
        actionRow.addView(micButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        controlCard.addView(actionRow);
        root.addView(controlCard);

        // ── 6. Text Input Card ──
        LinearLayout textCard = new LinearLayout(this);
        textCard.setOrientation(LinearLayout.VERTICAL);
        textCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams textCardLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textCardLp.setMargins(0, dp(14), 0, 0);
        textCard.setLayoutParams(textCardLp);
        textCard.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 16));

        textInput = new EditText(this);
        textInput.setHint(I18n.get(this, "輸入指令（例如：「看我現在螢幕上有什麼？」）", "Type text command (e.g., 'What is on my screen?')"));
        textInput.setHintTextColor(CrewTheme.TEXT_MUTED);
        textInput.setTextColor(CrewTheme.TEXT_PRIMARY);
        textInput.setTextSize(12);
        textInput.setMinLines(2);
        textInput.setGravity(Gravity.TOP | Gravity.START);
        textInput.setBackground(CrewTheme.createCard(this, CrewTheme.BG_PRIMARY, CrewTheme.BORDER_SUBTLE, 10));
        textInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        textCard.addView(textInput);

        textSendButton = new Button(this);
        textSendButton.setText(I18n.get(this, "送出", "Send"));
        textSendButton.setTextSize(12);
        textSendButton.setTextColor(CrewTheme.TEXT_PRIMARY);
        textSendButton.setBackground(CrewTheme.createCard(this, CrewTheme.BG_ELEVATED, CrewTheme.BORDER_INDIGO, 10));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        sendLp.setMargins(0, dp(8), 0, 0);
        textCard.addView(textSendButton, sendLp);

        // ── 7. Transcript Area ──
        TextView transcriptTitle = new TextView(this);
        transcriptTitle.setText(I18n.get(this, "即時逐字稿", "Live Transcript"));
        transcriptTitle.setTextSize(12);
        transcriptTitle.setTypeface(Typeface.DEFAULT_BOLD);
        transcriptTitle.setTextColor(CrewTheme.TEAL_300);
        transcriptTitle.setPadding(dp(4), dp(18), 0, dp(6));
        root.addView(transcriptTitle);

        transcript = new TextView(this);
        transcript.setText(I18n.get(this, "（通話中的語音辨識與 Gemini 即時回覆將動態顯示在這裡）", "(Voice recognition and Gemini realtime replies will appear here)"));
        transcript.setTextSize(12);
        transcript.setTextColor(CrewTheme.TEXT_SECONDARY);
        transcript.setTypeface(Typeface.MONOSPACE);
        transcript.setPadding(dp(14), dp(12), dp(14), dp(12));
        transcript.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 14));
        transcript.setMinLines(5);
        LinearLayout.LayoutParams transcriptLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        root.addView(transcript, transcriptLp);
        root.addView(textCard);

        LinearLayout diagnosticCard = new LinearLayout(this);
        diagnosticCard.setOrientation(LinearLayout.VERTICAL);
        diagnosticCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        diagnosticCard.setBackground(CrewTheme.createCard(
                this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 12));
        LinearLayout.LayoutParams diagnosticLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagnosticLp.setMargins(0, dp(14), 0, 0);
        diagnosticCard.setLayoutParams(diagnosticLp);
        diagnosticButton = makeControlButton();
        diagnosticButton.setText(I18n.get(this, "進階診斷 · 執行語音自檢", "Advanced diagnostics · Run voice check"));
        diagnosticButton.setTextSize(11);
        setButtonCard(diagnosticButton, CrewTheme.BG_ELEVATED, CrewTheme.BORDER_SUBTLE, 10);
        diagnosticCard.addView(diagnosticButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        diagnosticText = new TextView(this);
        diagnosticText.setText(I18n.get(this,
                "需要時檢查麥克風、網路、Gemini 與音訊送出。",
                "Checks mic, network, Gemini, and audio sending when needed."));
        diagnosticText.setTextSize(10);
        diagnosticText.setTextColor(CrewTheme.TEXT_MUTED);
        diagnosticText.setPadding(dp(4), dp(6), dp(4), 0);
        diagnosticCard.addView(diagnosticText);
        advancedControls.addView(diagnosticCard);
        Button advancedToggle = makeControlButton();
        advancedToggle.setText(I18n.get(this, "進階通話設定 ▾", "Advanced call settings ▾"));
        advancedToggle.setOnClickListener(v -> {
            boolean expand = advancedControls.getVisibility() != View.VISIBLE;
            advancedControls.setVisibility(expand ? View.VISIBLE : View.GONE);
            advancedToggle.setText(expand
                    ? I18n.get(this, "進階通話設定 ▴", "Advanced call settings ▴")
                    : I18n.get(this, "進階通話設定 ▾", "Advanced call settings ▾"));
        });
        LinearLayout.LayoutParams advancedLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        advancedLp.setMargins(0, dp(16), 0, 0);
        root.addView(advancedToggle, advancedLp);
        root.addView(advancedControls);

        setContentView(scroll);

        // Event Listeners
        callButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleCall(); }
        });
        diagnosticButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runVoiceDiagnostic(); }
        });
        textSendButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String text = textInput.getText().toString().trim();
                if (text.isEmpty()) { updateStatus(CrewTheme.AMBER_400, I18n.get(NativeLiveActivity.this, "請先輸入指令", "Please enter a command first")); return; }
                NativeGeminiLiveClient client = liveClient();
                if (client == null || !client.isRunning()) { updateStatus(CrewTheme.AMBER_400, I18n.get(NativeLiveActivity.this, "請先開始 Gemini Live 通話", "Please start Live Call first")); return; }
                if (client.sendText(text)) {
                    textInput.setText("");
                    updateStatus(CrewTheme.TEAL_400, I18n.get(NativeLiveActivity.this, "文字已送出，等待回覆…", "Text sent, waiting for reply..."));
                } else updateStatus(CrewTheme.ROSE_500, I18n.get(NativeLiveActivity.this, "文字送出失敗，請確認連線", "Failed to send text"));
            }
        });
        interruptionButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!isCallActive()) return;
                NativeLiveService.toggleVoiceInterruption();
                refreshAssistantControls();
            }
        });
        awakeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                FloatingBubbleManager.toggleKeepAwake(NativeLiveActivity.this);
                refreshAssistantControls();
            }
        });
        noiseButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String current = AppConfig.getNoiseMode(NativeLiveActivity.this);
                String next = "auto".equals(current) ? "noisy" : ("noisy".equals(current) ? "quiet" : "auto");
                AppConfig.setNoiseMode(NativeLiveActivity.this, next);
                NativeGeminiLiveClient client = liveClient();
                if (client != null) client.setNoiseMode(next);
                refreshAssistantControls();
            }
        });
        outputButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String next = "media".equals(AppConfig.getAudioOutput(NativeLiveActivity.this)) ? "call" : "media";
                AppConfig.setAudioOutput(NativeLiveActivity.this, next);
                refreshAssistantControls();
                Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this,
                        "輸出模式將於下次 Live 通話套用", "Output mode will apply to the next Live call"), Toast.LENGTH_SHORT).show();
            }
        });
        noiseSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                AppConfig.setNoiseSuppression(NativeLiveActivity.this, progress);
                NativeGeminiLiveClient client = liveClient();
                if (client != null) client.setNoiseSuppression(progress);
                updateNoiseLevel(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this, "雜音防打斷強度已調整", "Noise guard adjusted"), Toast.LENGTH_SHORT).show();
            }
        });
        interruptionSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                AppConfig.setInterruptionSensitivity(NativeLiveActivity.this, progress);
                NativeGeminiLiveClient client = liveClient();
                if (client != null) client.setInterruptionSensitivity(progress);
                updateInterruptionLevel(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this, "插話靈敏度已調整", "Barge-in sensitivity adjusted"), Toast.LENGTH_SHORT).show();
            }
        });
        agentStepsSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int steps = progress + 1;
                AppConfig.setAgentMaxSteps(NativeLiveActivity.this, steps);
                NativeGeminiLiveClient client = liveClient();
                if (client != null) client.setAgentMaxSteps(steps);
                updateAgentSteps(steps);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        stopAgentButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean stopped = NativeLiveService.hasActiveAgentTask()
                        ? NativeLiveService.stopAgentTask() : NativeLiveService.interruptAiSpeech();
                if (stopped) updateStatus(CrewTheme.AMBER_400, I18n.get(NativeLiveActivity.this, "Agent 任務已停止", "Agent task stopped"));
                else Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this, "目前沒有執行中的 Agent 任務", "No Agent task is running"), Toast.LENGTH_SHORT).show();
                refreshAssistantControls();
            }
        });
        micButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!isCallActive()) return;
                if (NativeLiveService.isAiSpeaking()) {
                    NativeLiveService.interruptAiSpeech();
                    refreshAssistantControls();
                    return;
                }
                boolean muted = NativeLiveService.toggleAgentMute();
                Toast.makeText(NativeLiveActivity.this, muted ? I18n.get(NativeLiveActivity.this, "麥克風已靜音", "Microphone muted") : I18n.get(NativeLiveActivity.this, "聆聽中", "Listening"), Toast.LENGTH_SHORT).show();
                refreshAssistantControls();
            }
        });
        screenButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!isCallActive()) return;
                boolean sent = NativeLiveService.sendScreenSnapshot();
                updateStatus(sent ? CrewTheme.CYAN_400 : CrewTheme.ROSE_500,
                        sent ? I18n.get(NativeLiveActivity.this, "正在擷取並傳送螢幕…", "Capturing and sending screen...")
                                : I18n.get(NativeLiveActivity.this, "無法取得畫面", "Screen unavailable"));
            }
        });
        cameraButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { captureAndSendCamera(); }
        });
        refreshAssistantControls();

    }

    @Override protected void onResume() {
        super.onResume();
        refreshGeminiKeyUi();
        NativeLiveService.setRuntimeStateListener(this);
        onRuntimeStateChanged();

        if (waitingForGeminiKeySettings) {
            String key = AppConfig.getGeminiApiKey(this);
            if (key != null && key.trim().length() >= 20) {
                waitingForGeminiKeySettings = false;
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (!isFinishing()
                                && !NativeLiveService.isCallRequested()) {
                            toggleCall();
                        }
                    }
                }, 250L);
            }
        }
    }

    @Override protected void onPause() {
        NativeLiveService.clearRuntimeStateListener(this);
        super.onPause();
    }

    @Override public void onRuntimeStateChanged() {
        if (isFinishing() || callButton == null) return;
        FloatingBubbleManager manager = FloatingBubbleManager.getInstance(this);
        RuntimeUiState state = manager.getLiveUiState();
        boolean requested = NativeLiveService.isCallRequested();
        String title = state.title;
        if (!requested && !state.isError()) title = I18n.get(this, "待命", "Ready");
        if (requested && NativeLiveService.hasActiveAgentTask()) title = I18n.get(this, "正在執行任務…", "Working…");
        else if (requested && NativeLiveService.isAiSpeaking()) title = I18n.get(this, "Gemini 正在回覆", "Gemini is speaking");
        else if (requested && NativeLiveService.isAgentMuted()) title = I18n.get(this, "麥克風已靜音", "Microphone muted");
        statusText.setText(title);
        statusDot.setTextColor(state.isError() ? CrewTheme.ROSE_500
                : requested ? CrewTheme.TEAL_400 : CrewTheme.TEXT_MUTED);
        String recent = manager.getLiveTranscriptForDisplay();
        transcript.setText(recent.isEmpty()
                ? I18n.get(this, "（通話中的最近對話將顯示於此）", "(Recent conversation appears here)")
                : recent);
        updateCallButtonUi(requested);
        refreshAssistantControls();
    }

    @Override public void onLiveMicrophoneLevel(double dbfs, double gateDbfs, boolean sending) {
        if (!isFinishing()) updateMicrophoneMeter(dbfs, gateDbfs, sending);
    }

    private void refreshGeminiKeyUi() {
        if (geminiKeyStatusText == null || geminiKeySettingsButton == null) return;

        String key = AppConfig.getGeminiApiKey(this);
        boolean configured = key != null && key.trim().length() >= 20;

        geminiKeyStatusText.setText(configured
                ? I18n.get(this, "Gemini · Ready", "Gemini · Ready")
                : I18n.get(this, "Gemini · 需要 API Key", "Gemini · API key required"));
        geminiKeyStatusText.setTextColor(
                configured ? CrewTheme.EMERALD_400 : CrewTheme.AMBER_400);

        geminiKeySettingsButton.setVisibility(configured ? View.GONE : View.VISIBLE);
        geminiKeySettingsButton.setText(I18n.get(this, "設定 API Key", "Set API Key"));
    }

    private void openGeminiKeySettings(boolean resumeCallAfterSave) {
        waitingForGeminiKeySettings = resumeCallAfterSave;
        if (resumeCallAfterSave) {
            Toast.makeText(
                    this,
                    I18n.get(this,
                        "請先在設定頁填入 Gemini API Key；完成後返回即可繼續。",
                        "Set your Gemini API Key in Settings, then return to continue."),
                    Toast.LENGTH_LONG).show();
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_GEMINI_KEY_SETTINGS, true);
        startActivity(intent);
    }

    private Button makeControlButton() {
        Button button = new Button(this);
        button.setTextSize(10.5f);
        button.setAllCaps(false);
        button.setTextColor(CrewTheme.TEXT_PRIMARY);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setIncludeFontPadding(false);
        button.setStateListAnimator(null);
        button.setPadding(dp(4), dp(4), dp(4), dp(4));
        return button;
    }

    private boolean isCallActive() {
        NativeGeminiLiveClient client = liveClient();
        if (client != null && client.isRunning()) return true;
        updateStatus(CrewTheme.AMBER_400, I18n.get(this, "請先開始 Live 通話", "Please start Live Call first"));
        return false;
    }

    private void setButtonCard(Button btn, int bgColor, int borderColor, float radiusDp) {
        if (btn == null) return;
        btn.setBackground(CrewTheme.createCard(this, bgColor, borderColor, radiusDp));
        btn.setStateListAnimator(null);
        btn.setPadding(dp(4), dp(4), dp(4), dp(4));
    }

    private void refreshAssistantControls() {
        if (interruptionButton == null) return;
        NativeGeminiLiveClient client = liveClient();
        boolean active = client != null && client.isRunning();
        boolean allowInterruption = active && client.isVoiceInterruptionAllowed();
        interruptionButton.setText(allowInterruption
                ? I18n.get(this, "插話：允許", "Barge-in: On")
                : I18n.get(this, "插話：關閉", "Barge-in: Off"));
        setButtonCard(interruptionButton, allowInterruption ? Color.parseColor("#064E3B") : Color.parseColor("#78350F"), allowInterruption ? CrewTheme.EMERALD_500 : CrewTheme.AMBER_500, 10);
        boolean awake = FloatingBubbleManager.isKeepAwakeActive();
        awakeButton.setText(awake
                ? I18n.get(this, "螢幕：常亮", "Screen: Awake")
                : I18n.get(this, "螢幕：跟隨", "Screen: System"));
        setButtonCard(awakeButton, awake ? Color.parseColor("#422006") : CrewTheme.BG_ELEVATED, awake ? CrewTheme.AMBER_500 : CrewTheme.BORDER_SUBTLE, 10);
        String noise = client != null ? client.getNoiseMode() : AppConfig.getNoiseMode(this);
        noiseButton.setText("noisy".equals(noise)
                ? I18n.get(this, "環境：嘈雜", "Environment: Noisy")
                : ("quiet".equals(noise)
                    ? I18n.get(this, "環境：安靜", "Environment: Quiet")
                    : I18n.get(this, "環境：自動", "Environment: Auto")));
        setButtonCard(noiseButton, "noisy".equals(noise) ? Color.parseColor("#78350F") : CrewTheme.BG_ELEVATED, "noisy".equals(noise) ? CrewTheme.AMBER_500 : CrewTheme.BORDER_SUBTLE, 10);
        if (outputButton != null) {
            boolean media = "media".equals(AppConfig.getAudioOutput(this));
            outputButton.setText(media
                    ? I18n.get(this, "音訊：媒體輸出", "Audio: Media")
                    : I18n.get(this, "音訊：通話輸出", "Audio: Call"));
            outputButton.setTextColor(CrewTheme.TEXT_PRIMARY);
            setButtonCard(outputButton, media ? Color.parseColor("#164E63") : Color.parseColor("#3F1D5B"), media ? CrewTheme.TEAL_400 : CrewTheme.INDIGO_400, 10);
        }
        int suppression = client != null ? client.getNoiseSuppression() : AppConfig.getNoiseSuppression(this);
        if (noiseSlider != null && noiseSlider.getProgress() != suppression) noiseSlider.setProgress(suppression);
        updateNoiseLevel(suppression);
        int sensitivity = client != null ? client.getInterruptionSensitivity() : AppConfig.getInterruptionSensitivity(this);
        if (interruptionSlider != null && interruptionSlider.getProgress() != sensitivity) interruptionSlider.setProgress(sensitivity);
        updateInterruptionLevel(sensitivity);
        int agentSteps = client != null ? client.getAgentMaxSteps() : AppConfig.getAgentMaxSteps(this);
        if (agentStepsSlider != null && agentStepsSlider.getProgress() != agentSteps - 1) agentStepsSlider.setProgress(agentSteps - 1);
        updateAgentSteps(agentSteps);
        if (stopAgentButton != null) {
            boolean activeTask = active && client.hasActiveAgentTask();
            boolean speaking = active && client.isAiSpeaking();
            stopAgentButton.setVisibility(activeTask || speaking ? View.VISIBLE : View.GONE);
            stopAgentButton.setText(activeTask ? I18n.get(this, "■ 停止任務", "■ Stop task")
                    : I18n.get(this, "■ 停止回覆", "■ Stop reply"));
        }
        cameraButton.setText(NativeLiveService.isCameraSharing()
                ? I18n.get(this, "停止相機", "Stop camera") : I18n.get(this, "📷 拍照", "📷 Photo"));
        screenButton.setText(I18n.get(this, "▣ 看螢幕", "▣ Screen"));
        boolean muted = active && client.isAgentMuted();
        micButton.setText(active && client.isAiSpeaking() ? I18n.get(this, "打斷回覆", "Interrupt")
                : muted ? I18n.get(this, "🔇 已靜音", "🔇 Muted") : I18n.get(this, "🎙️ 聆聽", "🎙️ Listen"));
        boolean ready = active && client.isSetupReady();
        cameraButton.setEnabled(ready || NativeLiveService.isCameraSharing());
        screenButton.setEnabled(ready);
        micButton.setEnabled(ready);
        int inactive = Color.parseColor("#475569");
        cameraButton.setTextColor(active ? CrewTheme.TEXT_PRIMARY : inactive);
        screenButton.setTextColor(active ? CrewTheme.TEXT_PRIMARY : inactive);
        micButton.setTextColor(active ? CrewTheme.TEXT_PRIMARY : inactive);
        setButtonCard(cameraButton, CrewTheme.BG_ELEVATED, CrewTheme.BORDER_SUBTLE, 12);
        setButtonCard(screenButton, CrewTheme.BG_ELEVATED, CrewTheme.BORDER_SUBTLE, 12);
        setButtonCard(micButton, muted ? Color.parseColor("#881337") : CrewTheme.TEAL_500, muted ? CrewTheme.ROSE_500 : CrewTheme.TEAL_400, 12);
    }

    private String nextLiveTone(String current) {
        String[] tones = new String[]{"natural", "warm", "lively", "professional", "calm", "urgent"};
        for (int i = 0; i < tones.length; i++) if (tones[i].equals(current)) return tones[(i + 1) % tones.length];
        return "warm";
    }

    private String liveToneLabel(String tone) {
        if ("natural".equals(tone)) return I18n.get(this, "自然", "Natural");
        if ("lively".equals(tone)) return I18n.get(this, "活潑", "Lively");
        if ("professional".equals(tone)) return I18n.get(this, "專業", "Professional");
        if ("calm".equals(tone)) return I18n.get(this, "沉穩", "Calm");
        if ("urgent".equals(tone)) return I18n.get(this, "緊急", "Urgent");
        return I18n.get(this, "溫暖", "Warm");
    }

    private void updateInterruptionLevel(int value) {
        if (interruptionLevelText == null) return;
        interruptionLevelText.setText(value < 35 ? I18n.get(this, "低", "Low") : (value > 70 ? I18n.get(this, "高", "High") : I18n.get(this, "中", "Med")));
    }

    private void updateAgentSteps(int steps) {
        if (agentStepsText != null) agentStepsText.setText(String.valueOf(Math.max(1, Math.min(100, steps))));
    }

    private String voicePresetLabel(String preset) {
        if ("professional".equals(preset)) return I18n.get(this, "專業顧問", "Professional");
        if ("teacher".equals(preset)) return I18n.get(this, "活潑導師", "Lively Tutor");
        if ("calm".equals(preset)) return I18n.get(this, "沉穩管家", "Calm Guide");
        if ("command".equals(preset)) return I18n.get(this, "指揮模式", "Command");
        if ("warm".equals(preset)) return I18n.get(this, "溫暖夥伴", "Warm Companion");
        return I18n.get(this, "自訂音色", "Custom voice");
    }

    private void showVoicePresetDialog() {
        final String[] ids = {"warm", "professional", "teacher", "calm", "command"};
        final String[] voices = {"Kore", "Charon", "Aoede", "Fenrir", "Puck"};
        final String[] tones = {"warm", "professional", "lively", "calm", "urgent"};
        String[] labels = {
                I18n.get(this, "溫暖夥伴 · Kore · 溫暖", "Warm Companion · Kore · Warm"),
                I18n.get(this, "專業顧問 · Charon · 專業", "Professional · Charon · Professional"),
                I18n.get(this, "活潑導師 · Aoede · 活潑", "Lively Tutor · Aoede · Lively"),
                I18n.get(this, "沉穩管家 · Fenrir · 沉穩", "Calm Guide · Fenrir · Calm"),
                I18n.get(this, "指揮模式 · Puck · 緊急", "Command · Puck · Urgent")};
        new android.app.AlertDialog.Builder(this).setTitle(I18n.get(this, "🎭 角色聲音與語氣", "🎭 Voice & tone preset"))
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        AppConfig.applyVoicePreset(NativeLiveActivity.this, ids[which], voices[which], tones[which]);
                        refreshAssistantControls();
                        Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this,
                                "角色預設將於下次 Live 通話套用", "Preset will apply to the next Live call"), Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton(I18n.get(this, "取消", "Cancel"), null).show();
    }

    private void updateNoiseLevel(int value) {
        if (noiseLevelText == null) return;
        String label = value < 35 ? I18n.get(this, "低", "Low") : (value < 70 ? I18n.get(this, "中", "Med") : I18n.get(this, "高", "High"));
        noiseLevelText.setText(label);
    }

    private void updateMicrophoneMeter(double dbfs, double gateDbfs, boolean sending) {
        lastMicDbfs = dbfs;
        lastMicMeterAt = System.currentTimeMillis();
        if (sending) observedMicSend = true;
        if (microphoneMeterText == null) return;
        String db = String.format(java.util.Locale.US, "%.0f", dbfs);
        String gate = String.format(java.util.Locale.US, "%.0f", gateDbfs);
        microphoneMeterText.setText(I18n.get(this, "收音 ", "Mic ") + db + " dB · "
            + I18n.get(this, "防打斷門檻 ", "Guard ") + gate + " dB · "
            + (sending ? I18n.get(this, "送出中", "Sending") : I18n.get(this, "已過濾", "Filtered")));
        microphoneMeterText.setTextColor(sending ? CrewTheme.TEAL_300 : CrewTheme.TEXT_MUTED);
    }

    private boolean hasNetworkConnection() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo info = cm == null ? null : cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception ignored) { return false; }
    }

    private void runVoiceDiagnostic() {
        boolean permission = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean network = hasNetworkConnection();
        NativeGeminiLiveClient client = liveClient();
        boolean liveReady = client != null && client.isRunning() && client.isSetupReady();
        if (!permission || !network || !liveReady) {
            String result = (permission ? "✓ 麥克風權限" : "✕ 麥克風權限") + "\n"
                    + (network ? "✓ 網路連線" : "✕ 網路連線") + "\n"
                    + (liveReady ? "✓ Gemini 已就緒" : "✕ Gemini 尚未就緒：請先開始 Live 通話");
            diagnosticText.setText(result);
            diagnosticText.setTextColor((!permission || !network) ? CrewTheme.ROSE_400 : CrewTheme.AMBER_400);
            return;
        }
        observedMicSend = false;
        final long startedAt = System.currentTimeMillis();
        diagnosticButton.setEnabled(false);
        diagnosticButton.setText(I18n.get(this, "請說一句話…（4 秒）", "Say a short phrase… (4 sec)"));
        diagnosticText.setText(I18n.get(this, "正在確認實際收音與 PCM 是否送出。", "Checking live microphone capture and PCM sending."));
        diagnosticText.setTextColor(CrewTheme.CYAN_400);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                boolean micSeen = lastMicMeterAt >= startedAt && lastMicDbfs > -90d;
                boolean sent = observedMicSend;
                NativeGeminiLiveClient current = liveClient();
                boolean stillReady = current != null && current.isRunning() && current.isSetupReady();
                boolean protectedWhileSpeaking = current != null && current.isAiSpeaking();
                String result = "✓ 麥克風權限\n✓ 網路連線\n"
                        + (stillReady ? "✓ Gemini 已連線" : "✕ Gemini 連線已中斷") + "\n"
                        + "✓ 播放輸出：" + (current == null ? "尚未初始化" : current.getAudioOutputBackend()) + "\n"
                        + (micSeen ? "✓ 收音 " + Math.round(lastMicDbfs) + " dB" : "✕ 沒有收到麥克風音量") + "\n"
                        + (sent ? "✓ PCM 音訊正在送出" : (protectedWhileSpeaking ? "✓ AI 播放中，收音保護啟用" : "✕ 尚未偵測到音訊送出"));
                diagnosticText.setText(result);
                diagnosticText.setTextColor(stillReady && micSeen && (sent || protectedWhileSpeaking) ? CrewTheme.EMERALD_400 : CrewTheme.ROSE_400);
                diagnosticButton.setEnabled(true);
                diagnosticButton.setText(I18n.get(NativeLiveActivity.this, "🧪 再次執行自檢", "🧪 Run again"));
            }
        }, 4000);
    }

    private void captureAndSendCamera() {
        if (!isCallActive()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 102);
            return;
        }
        if (NativeLiveService.isCameraSharing()) {
            NativeLiveService.toggleCameraSharing();
            refreshAssistantControls();
            return;
        }
        boolean started = NativeLiveService.sendCameraSnapshot();
        updateStatus(started ? CrewTheme.CYAN_400 : CrewTheme.ROSE_500,
                started ? I18n.get(this, "正在拍照並傳送…", "Capturing and sending photo...")
                        : I18n.get(this, "無法啟動相機，請確認權限", "Camera unavailable; check permission"));
    }

    private void updateCallButtonUi(boolean isCallActive) {
        if (isCallActive) {
            callButton.setText(I18n.get(this, "結束對話", "End conversation"));
            callButton.setBackground(CrewTheme.createGradientButton(
                    this, CrewTheme.ROSE_500, Color.parseColor("#9F1239"), 14));
        } else {
            callButton.setText(I18n.get(this, "開始對話", "Start conversation"));
            callButton.setBackground(CrewTheme.createGradientButton(
                    this, CrewTheme.TEAL_500, CrewTheme.INDIGO_600, 14));
        }
    }

    private void updateStatus(final int color, final String text) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (statusDot != null) statusDot.setTextColor(color);
                if (statusText != null) statusText.setText(text);
                refreshAssistantControls();
            }
        });
    }

    private void toggleCall() {
        if (NativeLiveService.isCallRequested()) {
            NativeLiveService.stop(this);
            updateStatus(CrewTheme.TEXT_MUTED, I18n.get(this, "正在結束通話", "Ending call"));
            return;
        }
        if (AppConfig.getGeminiApiKey(this).trim().length() < 20) {
            openGeminiKeySettings(true);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
            return;
        }
        NativeLiveService.start(this);
        onRuntimeStateChanged();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_RECORD_AUDIO && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            refreshAssistantControls(); // permission alone never starts a call
        }
        else if (requestCode == REQUEST_RECORD_AUDIO) updateStatus(CrewTheme.ROSE_500, "未取得麥克風權限");
    }

    private void showCustomPromptDialog() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(AppConfig.getCustomSystemPrompt(this));
        input.setHint(I18n.get(this, "例如：「你是一位幽默熱情的隨身助理，說話風趣精簡，稱呼我為指揮官...」", "e.g. 'You are a witty, concise tactical AI assistant. Address me as Commander...'"));
        input.setHintTextColor(CrewTheme.TEXT_MUTED);
        input.setTextColor(CrewTheme.TEXT_PRIMARY);
        input.setTextSize(13);
        input.setMinLines(5);
        input.setMaxLines(10);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackground(CrewTheme.createCard(this, CrewTheme.BG_PRIMARY, CrewTheme.BORDER_SUBTLE, 12));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(10), dp(20), dp(10));
        container.addView(input);

        new android.app.AlertDialog.Builder(this)
            .setTitle("🧠 " + I18n.get(this, "自訂語音模型 Prompt", "Custom Voice Prompt"))
            .setMessage(I18n.get(this, "在此設定專屬於您的 AI 角色、稱呼與說話風格。此設定具最高優先權，將於下次通話生效。", "Define your AI persona, tone, and preferences. Takes top priority in live sessions."))
            .setView(container)
            .setPositiveButton(I18n.get(this, "儲存", "Save"), new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int which) {
                    AppConfig.setCustomSystemPrompt(NativeLiveActivity.this, input.getText().toString());
                    Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this, "✅ 已儲存自訂 Prompt！", "✅ Custom Prompt saved!"), Toast.LENGTH_SHORT).show();
                    refreshAssistantControls();
                }
            })
            .setNeutralButton(I18n.get(this, "清空/恢復預設", "Reset Default"), new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int which) {
                    AppConfig.setCustomSystemPrompt(NativeLiveActivity.this, "");
                    Toast.makeText(NativeLiveActivity.this, I18n.get(NativeLiveActivity.this, "已恢復預設 Prompt", "Reset to default prompt"), Toast.LENGTH_SHORT).show();
                    refreshAssistantControls();
                }
            })
            .setNegativeButton(I18n.get(this, "取消", "Cancel"), null)
            .show();
    }

    @Override protected void onDestroy() {
        NativeLiveService.clearRuntimeStateListener(this);
        handler.removeCallbacksAndMessages(null);
        // Closing controls is not hanging up. Only the service owns Live audio.
        super.onDestroy();
    }
}
