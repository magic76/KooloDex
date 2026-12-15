package com.crewpocket.helper;

public final class RuntimeUiStateTest {
    private static int assertions;

    private static void check(boolean value, String name) {
        assertions++;
        if (!value) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        RuntimeUiState sent = RuntimeUiState.success("已送出", "");
        check(sent.phase == RuntimeUiState.Phase.DONE, "success phase");
        check(sent.isSuccess(), "success severity");

        RuntimeUiState waiting =
                RuntimeUiState.waitingUser("需要你選擇", "第一個或第二個");
        check(waiting.needsAttention(), "waiting needs attention");
        check(waiting.recommendedAutoHideMs() == 6200L, "waiting stays longer");

        RuntimeUiState connecting =
                RuntimeUiState.fromLiveStatus("正在連線…", true);
        check(connecting.phase == RuntimeUiState.Phase.CONNECTING, "live connecting phase");

        RuntimeUiState failed =
                RuntimeUiState.fromLiveStatus("連線失敗", true);
        check(failed.isError(), "live error is structured");

        RuntimeUiState legacy =
                RuntimeUiState.fromLegacy("已框選", "直接說你想怎麼處理");
        check(legacy.phase == RuntimeUiState.Phase.CONTEXT_READY,
                "legacy compatibility maps context state");

        RuntimeUiState ready = RuntimeUiState.assistant(true, false, false, false, false, null, false);
        check(ready.phase == RuntimeUiState.Phase.CONNECTING, "pending is not listening");
        check(RuntimeUiState.assistant(true, true, false, false, true, null, true).phase
                == RuntimeUiState.Phase.MUTED, "muted phase");
        check(RuntimeUiState.assistant(true, true, true, true, true, null, true).phase
                == RuntimeUiState.Phase.WORKING, "task precedes speech and mute");
        check(RuntimeUiState.assistant(true, true, false, true, true, null, true).phase
                == RuntimeUiState.Phase.SPEAKING, "speech precedes mute");
        check(RuntimeUiState.assistant(true, true, false, false, false, null, true).phase
                == RuntimeUiState.Phase.LISTENING, "ready call listens");
        check(RuntimeUiState.assistant(false, false, false, false, false, failed, false).isError(),
                "failed startup remains visible");
        check(RuntimeUiState.assistant(false, false, true, true, true, null, false).phase
                == RuntimeUiState.Phase.IDLE, "idle ignores obsolete flags");
        System.out.println("PASS RuntimeUiStateTest: " + assertions + " checks");
    }
}
