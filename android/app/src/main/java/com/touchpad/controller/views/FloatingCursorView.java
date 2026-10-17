package com.touchpad.controller.views;

import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.touchpad.controller.R;
import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.engine.MotionProcessor;
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

public class FloatingCursorView extends FrameLayout {
    private static final int TAP_TIMEOUT_MS = 250;
    private static final int DOUBLE_TAP_TIMEOUT_MS = 300;
    private static final int LONG_PRESS_DRAG_TIMEOUT_MS = 500;

    private ImageView ivCursor;
    private PreferencesManager prefs;
    private HapticFeedbackHelper haptics;
    private WebSocketManager ws;
    private BluetoothController bt;

    // Movement tracking
    private float lastRawX, lastRawY;
    private float startRawX, startRawY;
    private float accumDx = 0f;
    private float accumDy = 0f;
    private long touchDownTime = 0;
    private long lastTapTime = 0;
    private boolean isRepositioning = false;
    private boolean hasMovedSignificantly = false;

    // Reposition coordinates offset
    private float dX, dY;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!hasMovedSignificantly) {
                isRepositioning = true;
                haptics.heavy();
                animate().scaleX(1.15f).scaleY(1.15f).setDuration(150).start();
            }
        }
    };

    public FloatingCursorView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public FloatingCursorView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public FloatingCursorView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        prefs = new PreferencesManager(context);
        haptics = new HapticFeedbackHelper(context, prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(context);

        setBackground(ContextCompat.getDrawable(context, R.drawable.bg_floating_cursor));
        setElevation(16f);

        ivCursor = new ImageView(context);
        ivCursor.setImageResource(R.drawable.ic_floating_cursor);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(ivCursor, lp);
    }

    private void dispatchMove(int dx, int dy) {
        if (ws.isConnected()) {
            ws.sendMouseMove(dx, dy);
        }
        if (bt.isConnected()) {
            bt.sendMouseEvent(MouseEventPacket.move(dx, dy));
        }
    }

    private void dispatchClick(String button) {
        if (ws.isConnected()) {
            ws.sendMouseEvent(MouseEventPacket.click(button));
        }
        if (bt.isConnected()) {
            bt.sendMouseEvent(MouseEventPacket.click(button));
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float rawX = event.getRawX();
        float rawY = event.getRawY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDownTime = System.currentTimeMillis();
                startRawX = rawX;
                startRawY = rawY;
                lastRawX = rawX;
                lastRawY = rawY;
                accumDx = 0;
                accumDy = 0;
                isRepositioning = false;
                hasMovedSignificantly = false;

                // For repositioning
                dX = getX() - rawX;
                dY = getY() - rawY;

                haptics.click();
                handler.postDelayed(longPressRunnable, LONG_PRESS_DRAG_TIMEOUT_MS);
                return true;

            case MotionEvent.ACTION_MOVE:
                float totalDeltaX = rawX - startRawX;
                float totalDeltaY = rawY - startRawY;
                float dist = (float) Math.hypot(totalDeltaX, totalDeltaY);

                if (dist > 15) {
                    hasMovedSignificantly = true;
                    if (!isRepositioning) {
                        handler.removeCallbacks(longPressRunnable);
                    }
                }

                if (isRepositioning) {
                    // Reposition floating button on phone screen
                    setX(rawX + dX);
                    setY(rawY + dY);
                } else {
                    // Drive PC cursor
                    float stepDx = rawX - lastRawX;
                    float stepDy = rawY - lastRawY;
                    lastRawX = rawX;
                    lastRawY = rawY;

                    MotionProcessor.MotionResult result = MotionProcessor.processCursorMotion(stepDx, stepDy, prefs);
                    accumDx += result.dx;
                    accumDy += result.dy;

                    int moveX = Math.round(accumDx);
                    int moveY = Math.round(accumDy);
                    if (moveX != 0 || moveY != 0) {
                        accumDx -= moveX;
                        accumDy -= moveY;
                        dispatchMove(moveX, moveY);
                    }

                    // Tactile nub deflection (clamp to +/- 10dp)
                    float iconOffsetX = Math.max(-14f, Math.min(14f, stepDx * 2f));
                    float iconOffsetY = Math.max(-14f, Math.min(14f, stepDy * 2f));
                    ivCursor.setTranslationX(iconOffsetX);
                    ivCursor.setTranslationY(iconOffsetY);
                }
                return true;

            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPressRunnable);

                // Return inner nub to center
                ivCursor.animate().translationX(0f).translationY(0f).setDuration(150).start();

                if (isRepositioning) {
                    isRepositioning = false;
                    animate().scaleX(1f).scaleY(1f).setDuration(150).start();
                    haptics.click();
                    return true;
                }

                long duration = System.currentTimeMillis() - touchDownTime;
                float upDist = (float) Math.hypot(rawX - startRawX, rawY - startRawY);

                if (duration <= TAP_TIMEOUT_MS && upDist <= 20) {
                    long now = System.currentTimeMillis();
                    if (now - lastTapTime <= DOUBLE_TAP_TIMEOUT_MS) {
                        // Double Tap -> Right Click
                        dispatchClick("right");
                        haptics.heavy();
                        lastTapTime = 0;
                    } else {
                        // Single Tap -> Left Click
                        dispatchClick("left");
                        haptics.click();
                        lastTapTime = now;
                    }
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPressRunnable);
                isRepositioning = false;
                ivCursor.animate().translationX(0f).translationY(0f).setDuration(150).start();
                animate().scaleX(1f).scaleY(1f).setDuration(150).start();
                return true;
        }
        return super.onTouchEvent(event);
    }
}
