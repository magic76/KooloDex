package com.crewpocket.helper;

public final class InspectorTaskStateTest {
    public static void main(String[] args) {
        expect(InspectorTaskState.ACTIVE,
                InspectorTaskState.classify(true, false, "", "", ""),
                "active state");
        expect(InspectorTaskState.CANCELLED,
                InspectorTaskState.classify(false, true, "Agent 任務已停止", "新使用者指令取代舊任務", ""),
                "cancelled state");
        expect(InspectorTaskState.FAILED,
                InspectorTaskState.classify(false, false, "Agent 任務結束：失敗", "未完成", ""),
                "failed state");
        expect(InspectorTaskState.FAILED,
                InspectorTaskState.classify(false, false, "Agent 任務結束", "blocked by runtime", ""),
                "terminal blocked state");
        expect(InspectorTaskState.COMPLETED,
                InspectorTaskState.classify(false, false, "Agent 任務結束", "", "stability blocked earlier"),
                "historical block alone must not make final task failed");
        expect(InspectorTaskState.COMPLETED,
                InspectorTaskState.classify(false, false, "Agent 任務結束", "", ""),
                "completed state");
        expect("已結束", InspectorTaskState.resultLabel(InspectorTaskState.COMPLETED, false, false, false),
                "terminal label must not imply verified success");
        expect("已結束 · 請確認結果", InspectorTaskState.resultLabel(InspectorTaskState.COMPLETED, true, false, false),
                "partial outcome remains visible");
        expect("Cancelled", InspectorTaskState.resultLabel(InspectorTaskState.CANCELLED, true, false, true),
                "cancelled not completed");
        expect("Running (last recorded)", InspectorTaskState.resultLabel(InspectorTaskState.ACTIVE, false, false, true),
                "stored active task may be stale");
        System.out.println("InspectorTaskStateTest passed");
    }

    private static void expect(String expected, String actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError(message + ": expected=" + expected + " actual=" + actual);
        }
    }
}
