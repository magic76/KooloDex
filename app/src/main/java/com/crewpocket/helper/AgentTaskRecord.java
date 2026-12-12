package com.crewpocket.helper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;

/** Compact in-memory audit record. Raw payloads deliberately never enter transcripts. */
final class AgentTaskRecord {
    final String taskId;
    String goalId = "";
    int goalTaskIndex = 0;
    long intentGeneration = -1L;
    final long startedAt = System.currentTimeMillis();
    final ArrayList<String> stepsSummary = new ArrayList<String>();
    final ArrayList<JSONObject> stepDiagnostics = new ArrayList<JSONObject>();
    final ArrayList<RefinedMemoryPolicy.Step> refinedMemorySteps =
            new ArrayList<RefinedMemoryPolicy.Step>();
    String recipeGoal = "";
    String recipeStartPackage = "";
    final HashMap<String, Integer> toolCounts = new HashMap<String, Integer>();
    final HashMap<String, Integer> refinedMemoryPackageCounts =
            new HashMap<String, Integer>();
    boolean refinedMemoryTerminalVerified;
    boolean refinedMemoryMediaPlaybackActive;
    String refinedMemoryTerminalPackage = "";
    int steps;
    int mutationActions;
    int observationActions;
    int consecutiveVisualObservations;
    String visualObservationFingerprint = "";
    int sameScreenVisualObservations;
    int blockedAttempts;
    boolean capabilityUnavailable;
    final HashMap<String, Integer> blockedAttemptReasons =
            new HashMap<String, Integer>();
    int consecutiveMutationFailures;
    int stabilityBlocks;
    boolean requireObservationAfterFailure;
    String lastFailedMutationSignature = "";
    String failedMutationScreenFingerprint = "";
    String lastSignature = "";
    String status = "";
    String blockedReason;
    String endReason = "";
    String finalReply = "";
    boolean awaitingModel;
    boolean watchdogPrompted;
    boolean userVisibleReplyProducedSinceLastAction;
    int finalSpeechRetryCount;
    String lastToolName = "";
    String lastTaskState = "";
    String lastCompletionEvidence = "";
    long lastSuccessfulMutationAtMs;
    String retryIntentFamily = "";
    int prematureModelReplies;
    int autonomyRecoveryAttempts;
    boolean requiresPostActionInspection;
    boolean postActionInspectionPrompted;
    boolean cancelled;
    String cancelCategory = "";
    // An enum describing evidence present at cancellation, not user text.
    String cancelProgressEvidence = "";
    boolean suspended;
    String suspensionReason = "";
    long suspendedAtMs;
    long accumulatedSuspendedMs;
    boolean finished;

    AgentTaskRecord(String id) { taskId = id; }

    void suspendForExternalWait(String reason) {
        if (finished || cancelled || suspended) return;
        suspended = true;
        suspensionReason = safe(reason);
        suspendedAtMs = System.currentTimeMillis();
        awaitingModel = false;
        watchdogPrompted = false;
        userVisibleReplyProducedSinceLastAction = false;
        finalSpeechRetryCount = 0;
    }

    void resumeFromExternalWait(String status) {
        if (finished || cancelled || !suspended) return;
        long now = System.currentTimeMillis();
        accumulatedSuspendedMs =
                AgentTaskLifecycleClock.accumulatedAfterResume(
                        accumulatedSuspendedMs,
                        suspendedAtMs,
                        now);
        suspended = false;
        suspendedAtMs = 0L;
        suspensionReason = "";
        awaitingModel = true;
        watchdogPrompted = false;
        userVisibleReplyProducedSinceLastAction = false;
        finalSpeechRetryCount = 0;
        this.status = safe(status);
    }

    long effectiveStartedAt(long nowMs) {
        return AgentTaskLifecycleClock.effectiveStartedAt(
                startedAt,
                accumulatedSuspendedMs,
                suspendedAtMs,
                suspended,
                nowMs);
    }

    int getToolCount(String name) {
        Integer value = toolCounts.get(name);
        return value == null ? 0 : value;
    }

    void incrementTool(String name) {
        toolCounts.put(name, getToolCount(name) + 1);
    }

    void resetVisualObservationLoop() {
        visualObservationFingerprint = "";
        sameScreenVisualObservations = 0;
    }

    void applyVisualObservationDecision(
            ObservationLoopPolicy.Decision decision) {
        if (decision == null) return;
        visualObservationFingerprint = safe(decision.fingerprint);
        sameScreenVisualObservations =
                Math.max(0, decision.nextSameScreenCount);
    }

    void recordBlockedAttempt(String rawCode) {
        String code = blockedCode(rawCode);
        blockedAttempts++;
        Integer count = blockedAttemptReasons.get(code);
        blockedAttemptReasons.put(
                code,
                count == null ? 1 : count + 1);
    }

    private JSONObject blockedAttemptReasonsJson() {
        JSONObject out = new JSONObject();
        for (String code : blockedAttemptReasons.keySet()) {
            try {
                out.put(code, Math.max(
                        0,
                        blockedAttemptReasons.get(code)));
            } catch (Exception ignored) {}
        }
        return out;
    }

    void setRecipeContext(String goal, String startPackage) {
        recipeGoal = safe(goal);
        recipeStartPackage = safe(startPackage);
    }

    void captureRefinedMemoryStep(
            String name,
            JSONObject args,
            JSONObject result,
            JSONObject beforeContext) {
        if (result == null) return;

        String afterPackage = "";
        JSONObject after = result.optJSONObject("after");
        if (after != null) {
            afterPackage = safe(after.optString("package", ""));
            if (!afterPackage.isEmpty()) {
                refinedMemoryTerminalPackage = afterPackage;
            }
        }

        String completion =
                safe(result.optString("completionEvidence", ""));
        if (!completion.isEmpty()) {
            refinedMemoryTerminalVerified =
                    result.optBoolean("verified", false)
                            || "VERIFIED".equalsIgnoreCase(
                                    result.optString(
                                            "verificationStatus", ""))
                            || "VERIFIED".equalsIgnoreCase(
                                    result.optString(
                                            "verification", ""));
            refinedMemoryMediaPlaybackActive =
                    result.optBoolean(
                            "mediaPlaybackActive", false);
        }

        if (!result.optBoolean("success", false)) return;
        String tool = safe(name);
        if (!"launch_app".equals(tool)
                && !"search_current_app".equals(tool)
                && !"commit_search".equals(tool)
                && !"tap_screen".equals(tool)
                && !"tap_element".equals(tool)
                && !"swipe_screen".equals(tool)
                && !"press_key".equals(tool)) {
            return;
        }

        String executionPackage = "";
        if ("launch_app".equals(tool)) {
            executionPackage = afterPackage;
        } else if (beforeContext != null) {
            executionPackage =
                    safe(beforeContext.optString("currentApp", ""));
        }
        if (executionPackage.isEmpty()) {
            executionPackage = afterPackage;
        }
        if (!executionPackage.isEmpty()) {
            Integer count =
                    refinedMemoryPackageCounts.get(executionPackage);
            refinedMemoryPackageCounts.put(
                    executionPackage,
                    count == null ? 1 : count + 1);
        }

        if (refinedMemorySteps.size()
                >= RefinedMemoryPolicy.MAX_PATTERN_STEPS + 3) {
            return;
        }

        JSONObject source = args == null ? new JSONObject() : args;
        String target =
                RefinedMemoryRefinery.targetFromArgs(tool, source);
        if (target.isEmpty()
                && ("tap_screen".equals(tool)
                    || "tap_element".equals(tool))) {
            target = result.optString(
                    "modelTarget",
                    result.optString("semanticTarget", ""));
        }
        refinedMemorySteps.add(
                new RefinedMemoryPolicy.Step(tool, target));
    }

    String primaryExecutionPackage() {
        String best = safe(refinedMemoryTerminalPackage);
        int bestCount = -1;
        for (java.util.Map.Entry<String, Integer> entry
                : refinedMemoryPackageCounts.entrySet()) {
            String pkg = safe(entry.getKey());
            int count = entry.getValue() == null
                    ? 0
                    : entry.getValue();
            if (pkg.isEmpty()) continue;
            if (count > bestCount
                    || (count == bestCount
                        && pkg.equals(refinedMemoryTerminalPackage))) {
                best = pkg;
                bestCount = count;
            }
        }
        return best.isEmpty() ? safe(recipeStartPackage) : best;
    }

    java.util.List<RefinedMemoryPolicy.Step>
            refinedMemoryStepsSnapshot() {
        return new ArrayList<RefinedMemoryPolicy.Step>(
                refinedMemorySteps);
    }

    void addStep(String name, JSONObject result) {
        String stepResult = result.optString("stepResult", "");
        String outcome = "STEP_PENDING".equals(stepResult)
                ? "待確認"
                : (result.optBoolean("success")
                        ? "成功"
                        : (result.optBoolean("cancelled") ? "已取消" : "失敗"));
        String detail = result.optString("message", result.optString("error", ""));
        // Launch can be accepted by Android but fail exact-package observation.
        // The success message otherwise masks LAUNCH_NOT_VISIBLE in Inspector.
        if ("launch_app".equals(name) && "失敗".equals(outcome)) {
            detail = LaunchFailureCodePolicy.classify(
                    result.optString("error", ""),
                    result.optString("verification", ""),
                    result.optBoolean("launchSubmitted", false));
        }
        stepsSummary.add(name + "：" + outcome
                + (detail.isEmpty() ? "" : "（" + detail + "）"));

        JSONObject diagnostic = new JSONObject();
        try {
            if ("launch_app".equals(name)) {
                if (result.has("launchSubmitted"))
                    diagnostic.put("launchSubmitted",
                            result.optBoolean("launchSubmitted", false));
                String verification = result.optString("verification", "");
                if ("LAUNCH_TARGET_VISIBLE".equals(verification)
                        || "LAUNCH_TARGET_NOT_VISIBLE".equals(verification))
                    diagnostic.put("launchVerification", verification);
            }
            String semanticAction = result.optString("semanticAction", "").trim();
            String target = AgentTapDiagnostic.targetFromRuntimeSignature(
                    name, semanticAction, lastSignature);
            if (!target.isEmpty()) {
                diagnostic.put("requestedTool", "phone_action")
                        .put("semanticAction", "TAP")
                        .put("target", target)
                        .put("resolvedTool", name);
                String semanticTarget = AgentTapDiagnostic.semanticTargetFromRuntimeSignature(
                        name, semanticAction, lastSignature);
                if (!semanticTarget.isEmpty()) {
                    diagnostic.put("semanticTarget", semanticTarget);
                }

                String locatorDecision =
                        result.optString("decision", "").trim();
                String resolvedFrom =
                        result.optString("resolvedFrom", "").trim();
                String verificationStatus =
                        result.optString("verificationStatus", "").trim();
                String verificationCode =
                        result.optString("verificationCode", "").trim();
                if (!locatorDecision.isEmpty()) {
                    diagnostic.put("locatorDecision", locatorDecision);
                }
                if (!resolvedFrom.isEmpty()) {
                    diagnostic.put("resolvedFrom", resolvedFrom);
                }
                if (result.has("confidence")) {
                    diagnostic.put(
                            "locatorConfidence",
                            result.optDouble("confidence", 0.0));
                }
                if (result.has("confidenceMargin")) {
                    diagnostic.put(
                            "locatorMargin",
                            result.optDouble("confidenceMargin", 0.0));
                }
                if (!verificationStatus.isEmpty()) {
                    diagnostic.put(
                            "verificationStatus",
                            verificationStatus);
                }
                if (!verificationCode.isEmpty()) {
                    diagnostic.put(
                            "verificationCode",
                            verificationCode);
                }
            }
        } catch (Exception ignored) {}
        stepDiagnostics.add(diagnostic);
    }

    private static void copyString(
            JSONObject from,
            JSONObject to,
            String key) throws Exception {
        String value = from.optString(key, "").trim();
        if (!value.isEmpty()) to.put(key, value);
    }

    private static String blockedCode(String value) {
        String raw = safe(value).toUpperCase();
        int colon = raw.indexOf('：');
        if (colon < 0) colon = raw.indexOf(':');
        if (colon > 0) raw = raw.substring(0, colon);
        raw = raw.replaceAll("[^A-Z0-9_]", "_")
                .replaceAll("_+", "_");
        if (raw.length() > 64) raw = raw.substring(0, 64);
        return raw.isEmpty() ? "RUNTIME_BLOCK" : raw;
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("taskId", taskId)
                    .put("goalId", goalId)
                    .put("goalTaskIndex", goalTaskIndex)
                    .put("startedAt", startedAt)
                    .put("steps", new JSONArray(stepsSummary))
                    .put("stepDiagnostics", new JSONArray(stepDiagnostics))
                    .put("stepCount", steps)
                    .put("mutationActions", mutationActions)
                    .put("consecutiveVisualObservations", consecutiveVisualObservations)
                    .put("sameScreenVisualObservations", sameScreenVisualObservations)
                    .put("blockedAttempts", blockedAttempts)
                    .put("capabilityUnavailable", capabilityUnavailable)
                    .put("blockedAttemptReasons", blockedAttemptReasonsJson())
                    .put("blockedReason", blockedReason == null ? "" : blockedReason)
                    .put("endReason", endReason)
                    .put("finalReply", finalReply)
                    .put("status", status)
                    .put("cancelled", cancelled)
                    .put("finished", finished)
                    .put("userVisibleReplyProduced", userVisibleReplyProducedSinceLastAction)
                    .put("finalSpeechRetryCount", finalSpeechRetryCount)
                    .put("lastToolName", lastToolName)
                    .put("lastTaskState", lastTaskState)
                    .put("lastCompletionEvidence", lastCompletionEvidence)
                    .put("lastSuccessfulMutationAtMs", lastSuccessfulMutationAtMs)
                    .put("retryIntentFamily", retryIntentFamily)
                    .put("prematureModelReplies", prematureModelReplies)
                    .put("autonomyRecoveryAttempts", autonomyRecoveryAttempts)
                    .put("cancelCategory", cancelCategory)
                    .put("cancelProgressEvidence", cancelProgressEvidence)
                    .put("suspended", suspended)
                    .put("suspensionReason", suspensionReason)
                    .put("suspendedAtMs", suspendedAtMs)
                    .put("accumulatedSuspendedMs", accumulatedSuspendedMs)
                    .put("refinedMemoryPrimaryPackage",
                            primaryExecutionPackage())
                    .put("refinedMemoryTerminalVerified",
                            refinedMemoryTerminalVerified)
                    .put("refinedMemoryMediaPlaybackActive",
                            refinedMemoryMediaPlaybackActive);
        } catch (Exception ignored) {}
        return json;
    }
}
