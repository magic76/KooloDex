package com.crewpocket.helper;

import java.util.Locale;

/** Privacy-safe terminal state classifier for Agent Inspector. */
final class InspectorTaskState {
    static final String ACTIVE = "ACTIVE";
    static final String WAITING_EXTERNAL = "WAITING_EXTERNAL";
    static final String COMPLETED = "COMPLETED";
    static final String CANCELLED = "CANCELLED";
    static final String FAILED = "FAILED";

    private InspectorTaskState() {}

    static String classify(boolean active,
                           boolean cancelled,
                           String status,
                           String endReason,
                           String blockedReason) {
        if (active) return ACTIVE;

        // blockedReason is intentionally not part of terminal-state identity.
        // A task can hit a temporary stability/policy block, recover, and still
        // complete successfully. Historical block evidence remains reported
        // separately by AgentInspectorStore.
        String text = ((status == null ? "" : status) + " "
                + (endReason == null ? "" : endReason))
                .toLowerCase(Locale.ROOT);

        if (cancelled || containsAny(text,
                "cancelled", "canceled", "user cancelled", "user canceled",
                "使用者取消", "任務已停止", "新使用者指令取代", "superseded")) {
            return CANCELLED;
        }

        if (containsAny(text,
                "failed", "error", "timeout", "timed out", "blocked",
                "失敗", "錯誤", "错误", "未完成", "逾時", "超時", "阻擋", "阻止")) {
            return FAILED;
        }
        return COMPLETED;
    }

    /** A terminated task is not necessarily a verified successful goal. */
    static String resultLabel(String state, boolean partial, boolean refusal, boolean english) {
        if (ACTIVE.equals(state)) return english ? "Running (last recorded)" : "執行中（最後記錄）";
        if (WAITING_EXTERNAL.equals(state)) return english ? "Waiting (last recorded)" : "等待處理（最後記錄）";
        if (CANCELLED.equals(state)) return english ? "Cancelled" : "已取消";
        if (FAILED.equals(state)) return english ? "Not completed" : "未完成";
        if (refusal || partial) return english ? "Ended · review outcome" : "已結束 · 請確認結果";
        if (COMPLETED.equals(state)) return english ? "Ended" : "已結束";
        return english ? "Outcome unknown" : "結果未確認";
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (needle != null && !needle.isEmpty() && value.contains(needle)) return true;
        }
        return false;
    }
}
