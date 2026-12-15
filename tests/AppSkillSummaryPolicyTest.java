package com.crewpocket.helper;

public final class AppSkillSummaryPolicyTest {
    public static void main(String[] args) {
        check(true, "PROCEDURE", true, "VERIFIED", 3, 100L);
        check(true, "PROCEDURE", true, "TRUSTED", 6, 100L);
        check(false, "PROCEDURE", false, "VERIFIED", 3, 100L);
        check(false, "PROCEDURE", true, "CANDIDATE", 1, 100L);
        check(false, "PROCEDURE", true, "STALE", 6, 100L);
        check(false, "PROCEDURE", true, "SUSPECT", 6, 100L);
        check(false, "PROCEDURE", true, "VERIFIED", 0, 100L);
        check(false, "PROCEDURE", true, "VERIFIED", 3, 0L);
        check(false, "CAPABILITY", true, "VERIFIED", 3, 100L);
        if (!"開始導航".equals(AppSkillSummaryPolicy.scopeLabel("NAVIGATION:START", false))
                || !"Select search result".equals(AppSkillSummaryPolicy.scopeLabel("SEARCH:RESULT", true))) {
            throw new AssertionError("Scope labels must not overstate verified operations");
        }
        if (!"開啟 App → 搜尋 → 點擊播放".equals(AppSkillSummaryPolicy.patternLabel(
                "OPEN_APP > SEARCH_QUERY > TAP_PLAY_CONTROL", false))) {
            throw new AssertionError("Verified pattern should be readable");
        }
        if (!"Other step".equals(AppSkillSummaryPolicy.patternLabel("UNKNOWN_TOKEN", true))
                || !"".equals(AppSkillSummaryPolicy.patternLabel("", true))) {
            throw new AssertionError("Unknown patterns must not imply an action");
        }
        System.out.println("PASS AppSkillSummaryPolicyTest");
    }
    private static void check(boolean expected, String type, boolean enabled,
                              String state, int success, long time) {
        if (AppSkillSummaryPolicy.isVerifiedProcedure(type, enabled, state, success, time) != expected) {
            throw new AssertionError("Unexpected verification badge: " + type + "/" + state + "/" + enabled);
        }
    }
}
