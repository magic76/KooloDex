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

    static String patternLabel(String pattern, boolean english) {
        String[] tokens = RefinedMemoryPolicy.canonicalPattern(pattern).split(" > ");
        StringBuilder text = new StringBuilder();
        for (String token : tokens) {
            String label;
            switch (token) {
                case "OPEN_APP": label = english ? "Open app" : "開啟 App"; break;
                case "SEARCH_QUERY": label = english ? "Search" : "搜尋"; break;
                case "COMMIT_SEARCH": label = english ? "Confirm search" : "確認搜尋"; break;
                case "SCROLL": label = english ? "Scroll" : "滑動"; break;
                case "BACK": label = english ? "Back" : "返回"; break;
                case "HOME": label = english ? "Home" : "回首頁"; break;
                case "TAP_PLAY_CONTROL": label = english ? "Tap play" : "點擊播放"; break;
                case "TAP_MEDIA_CONTROL": label = english ? "Tap media control" : "點擊媒體控制"; break;
                case "TAP_GOAL_ENTITY": label = english ? "Select requested result" : "選擇目標項目"; break;
                case "TAP_TERMINAL_CONTROL": label = english ? "Tap start control" : "點擊開始控制"; break;
                case "TAP_ACTION": label = english ? "Tap control" : "點擊控制項"; break;
                default: label = english ? "Other step" : "其他步驟"; break;
            }
            if (token.isEmpty()) continue;
            if (text.length() > 0) text.append(" → ");
            text.append(label);
        }
        return text.toString();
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
