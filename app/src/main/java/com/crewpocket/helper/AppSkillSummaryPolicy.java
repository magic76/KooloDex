package com.crewpocket.helper;

/** Presentation-only filter: configured shortcuts and hints are not execution evidence. */
final class AppSkillSummaryPolicy {
    private AppSkillSummaryPolicy() {}

    static boolean isVerifiedProcedure(String type, boolean enabled, String effectiveState,
                                       int successCount, long lastVerifiedAt) {
        return RefinedMemoryPolicy.TYPE_PROCEDURE.equals(type)
                && RefinedMemoryPolicy.isSelectable(enabled, effectiveState)
                && successCount > 0 && lastVerifiedAt > 0L;
    }

    static String scopeLabel(String scope, boolean english) {
        if ("MEDIA:PLAY".equals(scope)) return english ? "Play media" : "播放媒體";
        if ("MEDIA:PAUSE".equals(scope)) return english ? "Pause media" : "暫停媒體";
        if ("MEDIA:NEXT".equals(scope)) return english ? "Next track" : "下一首";
        if ("MEDIA:PREVIOUS".equals(scope)) return english ? "Previous track" : "上一首";
        if ("NAVIGATION:START".equals(scope)) return english ? "Start navigation" : "開始導航";
        if ("SEARCH:RESULT".equals(scope)) return english ? "Select search result" : "選擇搜尋結果";
        if ("APP:OPEN".equals(scope)) return english ? "Open app" : "開啟 App";
        return english ? "Media operation" : "媒體操作";
    }
}
