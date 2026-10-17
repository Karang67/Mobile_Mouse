package com.touchpad.controller.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.touchpad.controller.R;
import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.engine.MotionProcessor;
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

public class TouchpadSurfaceView extends View {
    private static final int TAP_THRESHOLD_PX = 15;
    private static final int TAP_MAX_DURATION_MS = 250;
    private static final int DOUBLE_TAP_TIMEOUT_MS = 280;

    private PreferencesManager prefs;
    private HapticFeedbackHelper haptics;
    private WebSocketManager ws;
    private BluetoothController bt;

    private float lastX, lastY;
    private float startX, startY;
    private float accumDx = 0f;
    private float accumDy = 0f;
    private long touchStartTime = 0;
    private long lastTapTime = 0;
    private boolean isDragging = false;
    private boolean isClickLocked = false;
    private boolean isAwaitingDoubleTapDrag = false;
    private boolean isTwoFingerScrolling = false;
    private float lastTwoFingerX, lastTwoFingerY;

    private final Handler tapHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSingleTapRunnable;

    // Visual touch feedback
    private float touchIndicatorX = -1;
    private float touchIndicatorY = -1;
    private boolean isTouching = false;
    private Paint touchPaint;
    private Paint gridPaint;
    private Paint textPaint;

    public TouchpadSurfaceView(Context context) {
        super(context);
        init(context);
    }

    public TouchpadSurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        prefs = new PreferencesManager(context);
        haptics = new HapticFeedbackHelper(context, prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(context);

        touchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        touchPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        touchPaint.setStyle(Paint.Style.STROKE);
        touchPaint.setStrokeWidth(3f);

        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(ContextCompat.getColor(context, R.color.touchpad_grid));
        gridPaint.setStrokeWidth(1.5f);
        gridPaint.setAlpha(80);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(ContextCompat.getColor(context, R.color.text_muted));
        textPaint.setTextSize(32f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setAlpha(120);
    }

    public void setClickLocked(boolean locked) {
        this.isClickLocked = locked;
    }

    private void dispatchMove(int dx, int dy) {
        if (ws.isConnected()) {
            ws.sendMouseMove(dx, dy);
        }
        if (bt.isConnected()) {
            bt.sendMouseEvent(MouseEventPacket.move(dx, dy));
        }
    }

    private void dispatchMouse(MouseEventPacket packet) {
        if (ws.isConnected()) {
            ws.sendMouseEvent(packet);
        }
        if (bt.isConnected()) {
            bt.sendMouseEvent(packet);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();

        // Subtle center crosshair grid
        canvas.drawLine(w * 0.2f, h * 0.5f, w * 0.8f, h * 0.5f, gridPaint);
        canvas.drawLine(w * 0.5f, h * 0.2f, w * 0.5f, h * 0.8f, gridPaint);

        // Disconnected hint if neither WS nor BT is connected
        if (!ws.isConnected() && !bt.isConnected()) {
            canvas.drawText("Tap Connect to pair with PC", w * 0.5f, h * 0.5f - 20, textPaint);
        }

        // Live debug stats
        if (ws.isConnected() || bt.isConnected()) {
            String stats = "Live: " + ws.lastEventStr + " | " + ws.currentLatencyMs + "ms";
            canvas.drawText(stats, w * 0.5f, 50, textPaint);
        }

        // Touch feedback circle
        if (isTouching && touchIndicatorX >= 0) {
            touchPaint.setStyle(Paint.Style.STROKE);
            touchPaint.setAlpha(255);
            canvas.drawCircle(touchIndicatorX, touchIndicatorY, 40, touchPaint);
            touchPaint.setAlpha(50);
            touchPaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(touchIndicatorX, touchIndicatorY, 20, touchPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        int action = event.getActionMasked();
        int pointerCount = event.getPointerCount();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                isTouching = true;
                touchStartTime = System.currentTimeMillis();
                startX = event.getX(0);
                startY = event.getY(0);
                lastX = startX;
                lastY = startY;
                accumDx = 0f;
                accumDy = 0f;
                touchIndicatorX = startX;
                touchIndicatorY = startY;
                invalidate();

                long sinceLastTap = touchStartTime - lastTapTime;
                if (prefs.isDoubleTapDrag() && sinceLastTap <= DOUBLE_TAP_TIMEOUT_MS) {
                    isAwaitingDoubleTapDrag = true;
                    cancelPendingSingleTap();
                } else {
                    isAwaitingDoubleTapDrag = false;
                }
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (pointerCount == 2 && prefs.isTwoFingerScroll()) {
                    isTwoFingerScrolling = true;
                    isAwaitingDoubleTapDrag = false;
                    cancelPendingSingleTap();
                    lastTwoFingerX = (event.getX(0) + event.getX(1)) / 2f;
                    lastTwoFingerY = (event.getY(0) + event.getY(1)) / 2f;
                } else if (pointerCount == 3 && prefs.isThreeFingerMiddle()) {
                    haptics.click();
                    dispatchMouse(MouseEventPacket.click("middle"));
                }
                break;

            case MotionEvent.ACTION_MOVE:
                touchIndicatorX = event.getX(0);
                touchIndicatorY = event.getY(0);
                invalidate();

                if (pointerCount >= 2 && isTwoFingerScrolling) {
                    float midX = (event.getX(0) + event.getX(1)) / 2f;
                    float midY = (event.getY(0) + event.getY(1)) / 2f;
                    float rawDx = midX - lastTwoFingerX;
                    float rawDy = midY - lastTwoFingerY;
                    lastTwoFingerX = midX;
                    lastTwoFingerY = midY;

                    MotionProcessor.MotionResult scroll = MotionProcessor.processScrollMotion(rawDx, rawDy, prefs);
                    if (scroll.dx != 0 || scroll.dy != 0) {
                        dispatchMouse(MouseEventPacket.scroll(scroll.dx, scroll.dy));
                    }
                    return true;
                }

                float currX = event.getX(0);
                float currY = event.getY(0);
                float rawDx = currX - lastX;
                float rawDy = currY - lastY;
                lastX = currX;
                lastY = currY;

                float totalDistFromStart = (float) Math.hypot(currX - startX, currY - startY);

                if (isAwaitingDoubleTapDrag && totalDistFromStart > TAP_THRESHOLD_PX && !isDragging) {
                    isDragging = true;
                    haptics.click();
                    dispatchMouse(MouseEventPacket.buttonDown("left"));
                }

                // Sub-pixel calculation with immediate transmission
                float sensitivity = 0.5f + prefs.getCursorSensitivity() * 2.2f;
                accumDx += rawDx * sensitivity;
                accumDy += rawDy * sensitivity;

                int stepDx = Math.round(accumDx);
                int stepDy = Math.round(accumDy);

                if (stepDx != 0 || stepDy != 0) {
                    accumDx -= stepDx;
                    accumDy -= stepDy;
                    dispatchMove(stepDx, stepDy);
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                isTouching = false;
                invalidate();

                float endX = event.getX(0);
                float endY = event.getY(0);
                long duration = System.currentTimeMillis() - touchStartTime;
                float distance = (float) Math.hypot(endX - startX, endY - startY);

                if (isTwoFingerScrolling) {
                    isTwoFingerScrolling = false;
                    return true;
                }

                if (isDragging) {
                    if (!isClickLocked) {
                        dispatchMouse(MouseEventPacket.buttonUp("left"));
                    }
                    isDragging = false;
                    isAwaitingDoubleTapDrag = false;
                    lastTapTime = System.currentTimeMillis();
                    return true;
                }

                boolean isTap = distance <= TAP_THRESHOLD_PX && duration <= TAP_MAX_DURATION_MS;
                if (isTap) {
                    long now = System.currentTimeMillis();
                    if (now - lastTapTime <= DOUBLE_TAP_TIMEOUT_MS) {
                        cancelPendingSingleTap();
                        haptics.doubleClick();
                        dispatchMouse(MouseEventPacket.doubleClick());
                        lastTapTime = 0;
                    } else {
                        lastTapTime = now;
                        cancelPendingSingleTap();
                        pendingSingleTapRunnable = () -> {
                            haptics.click();
                            dispatchMouse(MouseEventPacket.click("left"));
                            pendingSingleTapRunnable = null;
                        };
                        tapHandler.postDelayed(pendingSingleTapRunnable, DOUBLE_TAP_TIMEOUT_MS);
                    }
                }
                break;
        }

        return true;
    }

    private void cancelPendingSingleTap() {
        if (pendingSingleTapRunnable != null) {
            tapHandler.removeCallbacks(pendingSingleTapRunnable);
            pendingSingleTapRunnable = null;
        }
    }
}
