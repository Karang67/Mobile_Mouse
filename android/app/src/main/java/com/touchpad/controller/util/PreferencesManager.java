package com.touchpad.controller.util;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

public class PreferencesManager {
    private static final String PREF_SERVER_IP = "pref_server_ip";
    private static final String PREF_SERVER_PORT = "pref_server_port";
    private static final String PREF_SERVER_PIN = "pref_server_pin";
    private static final String PREF_CURSOR_SENSITIVITY = "pref_cursor_sensitivity";
    private static final String PREF_POINTER_ACCEL = "pref_pointer_accel";
    private static final String PREF_MAX_SPEED = "pref_max_speed";
    private static final String PREF_SCROLL_SPEED = "pref_scroll_speed";
    private static final String PREF_NATURAL_SCROLL = "pref_natural_scroll";
    private static final String PREF_HORIZONTAL_SCROLL = "pref_horizontal_scroll";
    private static final String PREF_HAPTICS = "pref_haptics";
    private static final String PREF_TWO_FINGER_SCROLL = "pref_two_finger_scroll";
    private static final String PREF_SINGLE_FINGER_EDGE_SCROLL = "pref_single_finger_edge_scroll";
    private static final String PREF_DOUBLE_TAP_DRAG = "pref_double_tap_drag";
    private static final String PREF_THREE_FINGER_MIDDLE = "pref_three_finger_middle";

    private final SharedPreferences prefs;

    public PreferencesManager(Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public String getServerIp() { return prefs.getString(PREF_SERVER_IP, "192.168.1.100"); }
    public void setServerIp(String ip) { prefs.edit().putString(PREF_SERVER_IP, ip).apply(); }

    public int getServerPort() {
        try {
            return prefs.getInt(PREF_SERVER_PORT, 8765);
        } catch (Exception e) {
            return 8765;
        }
    }
    public void setServerPort(int port) { prefs.edit().putInt(PREF_SERVER_PORT, port).apply(); }

    public String getServerPin() { return prefs.getString(PREF_SERVER_PIN, ""); }
    public void setServerPin(String pin) { prefs.edit().putString(PREF_SERVER_PIN, pin).apply(); }

    public float getCursorSensitivity() {
        try {
            int intVal = prefs.getInt(PREF_CURSOR_SENSITIVITY, 5);
            return intVal / 10.0f;
        } catch (Exception e) {
            try {
                return prefs.getFloat(PREF_CURSOR_SENSITIVITY, 0.55f);
            } catch (Exception ignored) {
                return 0.55f;
            }
        }
    }
    public void setCursorSensitivity(float v) { prefs.edit().putInt(PREF_CURSOR_SENSITIVITY, Math.round(v * 10)).apply(); }

    public float getPointerAccel() {
        try {
            int intVal = prefs.getInt(PREF_POINTER_ACCEL, 4);
            return intVal / 10.0f;
        } catch (Exception e) {
            try {
                return prefs.getFloat(PREF_POINTER_ACCEL, 0.35f);
            } catch (Exception ignored) {
                return 0.35f;
            }
        }
    }
    public void setPointerAccel(float v) { prefs.edit().putInt(PREF_POINTER_ACCEL, Math.round(v * 10)).apply(); }

    public int getMaxSpeed() {
        try {
            return prefs.getInt(PREF_MAX_SPEED, 45);
        } catch (Exception e) {
            return 45;
        }
    }
    public void setMaxSpeed(int v) { prefs.edit().putInt(PREF_MAX_SPEED, v).apply(); }

    public float getScrollSpeed() {
        try {
            int intVal = prefs.getInt(PREF_SCROLL_SPEED, 6);
            return intVal / 10.0f;
        } catch (Exception e) {
            try {
                return prefs.getFloat(PREF_SCROLL_SPEED, 0.65f);
            } catch (Exception ignored) {
                return 0.65f;
            }
        }
    }
    public void setScrollSpeed(float v) { prefs.edit().putInt(PREF_SCROLL_SPEED, Math.round(v * 10)).apply(); }

    public boolean isNaturalScroll() {
        try {
            return prefs.getBoolean(PREF_NATURAL_SCROLL, false);
        } catch (Exception e) {
            return false;
        }
    }
    public void setNaturalScroll(boolean v) { prefs.edit().putBoolean(PREF_NATURAL_SCROLL, v).apply(); }

    public boolean isHorizontalScroll() {
        try {
            return prefs.getBoolean(PREF_HORIZONTAL_SCROLL, true);
        } catch (Exception e) {
            return true;
        }
    }
    public void setHorizontalScroll(boolean v) { prefs.edit().putBoolean(PREF_HORIZONTAL_SCROLL, v).apply(); }

    public boolean isHapticsEnabled() {
        try {
            return prefs.getBoolean(PREF_HAPTICS, true);
        } catch (Exception e) {
            return true;
        }
    }
    public void setHapticsEnabled(boolean v) { prefs.edit().putBoolean(PREF_HAPTICS, v).apply(); }

    public boolean isTwoFingerScroll() {
        try {
            return prefs.getBoolean(PREF_TWO_FINGER_SCROLL, true);
        } catch (Exception e) {
            return true;
        }
    }

    public boolean isSingleFingerEdgeScroll() {
        try {
            return prefs.getBoolean(PREF_SINGLE_FINGER_EDGE_SCROLL, true);
        } catch (Exception e) {
            return true;
        }
    }

    public void setSingleFingerEdgeScroll(boolean v) {
        prefs.edit().putBoolean(PREF_SINGLE_FINGER_EDGE_SCROLL, v).apply();
    }

    public boolean isDoubleTapDrag() {
        try {
            return prefs.getBoolean(PREF_DOUBLE_TAP_DRAG, true);
        } catch (Exception e) {
            return true;
        }
    }

    public boolean isThreeFingerMiddle() {
        try {
            return prefs.getBoolean(PREF_THREE_FINGER_MIDDLE, true);
        } catch (Exception e) {
            return true;
        }
    }
}
