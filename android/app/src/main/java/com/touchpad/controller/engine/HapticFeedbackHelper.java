package com.touchpad.controller.engine;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import com.touchpad.controller.util.PreferencesManager;

public class HapticFeedbackHelper {
    private final Vibrator vibrator;
    private final PreferencesManager prefs;

    public HapticFeedbackHelper(Context context, PreferencesManager prefs) {
        this.vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        this.prefs = prefs;
    }

    public void click() {
        if (!prefs.isHapticsEnabled() || vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
        } else {
            vibrator.vibrate(15);
        }
    }

    public void doubleClick() {
        if (!prefs.isHapticsEnabled() || vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK));
        } else {
            vibrator.vibrate(new long[]{0, 15, 50, 15}, -1);
        }
    }

    public void heavy() {
        if (!prefs.isHapticsEnabled() || vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK));
        } else {
            vibrator.vibrate(35);
        }
    }
}
