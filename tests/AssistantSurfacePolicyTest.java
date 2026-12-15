package com.crewpocket.helper;

public final class AssistantSurfacePolicyTest {
    public static void main(String[] args) {
        check(AssistantSurfacePolicy.useFloatingDock(true, true), "visible authorized bubble");
        check(!AssistantSurfacePolicy.useFloatingDock(false, true), "revoked overlay permission");
        check(!AssistantSurfacePolicy.useFloatingDock(true, false), "hidden bubble stays hidden");
        check(!AssistantSurfacePolicy.useFloatingDock(false, false), "in-app fallback");
        check(gesture(false, true, 0, 100) == AssistantSurfacePolicy.Gesture.TAP, "short press");
        check(gesture(false, true, 1, 499) == AssistantSurfacePolicy.Gesture.TAP, "below hold threshold");
        check(gesture(false, true, 1, 500) == AssistantSurfacePolicy.Gesture.HOLD, "hold boundary");
        check(gesture(false, true, 2, 2000) == AssistantSurfacePolicy.Gesture.HOLD, "long release");
        check(gesture(true, true, 0, 1500) == AssistantSurfacePolicy.Gesture.NONE, "drag back or multitouch");
        check(gesture(false, false, 0, 1000) == AssistantSurfacePolicy.Gesture.NONE, "canceled release");
        check(gesture(false, true, 14, 1000) == AssistantSurfacePolicy.Gesture.NONE, "outside tap slop");
        check(gesture(false, true, 0, -1) == AssistantSurfacePolicy.Gesture.NONE, "invalid duration");
        System.out.println("PASS AssistantSurfacePolicyTest: 12 checks");
    }

    private static AssistantSurfacePolicy.Gesture gesture(boolean canceled, boolean released,
                                                         float distance, long time) {
        return AssistantSurfacePolicy.releaseGesture(canceled, released, distance, 14, time, 500);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
