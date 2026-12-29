package com.touchpad.controller.engine;

import com.touchpad.controller.util.PreferencesManager;

public class MotionProcessor {

    public static class MotionResult {
        public final int dx;
        public final int dy;

        public MotionResult(int dx, int dy) {
            this.dx = dx;
            this.dy = dy;
        }
    }

    public static MotionResult processCursorMotion(float dx, float dy, PreferencesManager prefs) {
        float sensitivity = 0.4f + prefs.getCursorSensitivity() * 1.8f;
        float outDx = dx * sensitivity;
        float outDy = dy * sensitivity;

        double speed = Math.hypot(dx, dy);
        float accelMultiplier = 1.0f + prefs.getPointerAccel() * (float) Math.min(speed / 40.0, 2.0);
        outDx *= accelMultiplier;
        outDy *= accelMultiplier;

        double outSpeed = Math.hypot(outDx, outDy);
        int maxSpeed = prefs.getMaxSpeed();
        if (outSpeed > maxSpeed) {
            double scale = maxSpeed / outSpeed;
            outDx *= scale;
            outDy *= scale;
        }

        return new MotionResult(Math.round(outDx), Math.round(outDy));
    }

    public static MotionResult processScrollMotion(float dx, float dy, PreferencesManager prefs) {
        float speed = 0.25f + prefs.getScrollSpeed() * 1.5f;
        float outDx = prefs.isHorizontalScroll() ? (dx * speed) : 0;
        float outDy = dy * speed;

        if (prefs.isNaturalScroll()) {
            outDy *= -1;
        }

        return new MotionResult(Math.round(outDx), Math.round(outDy));
    }

    /**
     * Calculates the physical pixel distance required to produce 1 scroll notch tick.
     * Lower scroll speed setting = larger pixel distance (slower, more precise).
     * Higher scroll speed setting = smaller pixel distance (faster).
     */
    public static float getScrollNotchDistance(float displayDensity, PreferencesManager prefs) {
        float speed = prefs.getScrollSpeed();
        // At speed 0.1: ~50dp per notch (ultra slow and precise)
        // At speed 0.65: ~30dp per notch (tactile mouse wheel feel)
        // At speed 1.0: ~18dp per notch (fast)
        float dpDistance = 50.0f - (Math.max(0.1f, Math.min(1.0f, speed)) * 32.0f);
        float density = displayDensity > 0.5f ? displayDensity : 2.5f;
        return Math.max(16.0f, dpDistance) * density;
    }
}
