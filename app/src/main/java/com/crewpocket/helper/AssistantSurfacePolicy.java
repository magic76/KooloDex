package com.crewpocket.helper;

/** Pure display/gesture choices; no microphone, camera or agent permissions. */
final class AssistantSurfacePolicy {
    enum Gesture { NONE, TAP, HOLD }

    private AssistantSurfacePolicy() {}

    static boolean useFloatingDock(boolean overlayAllowed, boolean bubbleVisible) {
        return overlayAllowed && bubbleVisible;
    }

    static Gesture releaseGesture(boolean movedOrCanceled, boolean released,
                                  float distance, float tapSlop,
                                  long durationMs, long longPressMs) {
        if (movedOrCanceled || !released || distance >= tapSlop
                || durationMs < 0 || longPressMs <= 0) return Gesture.NONE;
        return durationMs >= longPressMs ? Gesture.HOLD : Gesture.TAP;
    }
}
