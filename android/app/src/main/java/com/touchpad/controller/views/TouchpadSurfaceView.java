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
    private boolean isEdgeScrolling = false;
    private float lastTwoFingerX, lastTwoFingerY;
    private float accumScrollDy = 0f;
    private float accumScrollDx = 0f;
    private float displayDensity = 1f;

    private final Handler tapHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSingleTapRunnable;

    // Visual touch feedback
    private float touchIndicatorX = -1;
    private float touchIndicatorY = -1;
    private boolean isTouching = false;
    private Paint touchPaint;
    private Paint gridPaint;
    private Paint textPaint;
    private Paint edgeTrackPaint;
    private Paint edgeThumbPaint;
    private Paint edgeIconPaint;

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
        displayDensity = getResources().getDisplayMetrics().density;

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

        edgeTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgeTrackPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        edgeTrackPaint.setStyle(Paint.Style.STROKE);
        edgeTrackPaint.setStrokeWidth(1.5f * displayDensity);
        edgeTrackPaint.setAlpha(50);

        edgeThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgeThumbPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        edgeThumbPaint.setStyle(Paint.Style.FILL);

        edgeIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgeIconPaint.setColor(ContextCompat.getColor(context, R.color.bg_primary));
        edgeIconPaint.setTextSize(11f * displayDensity);
        edgeIconPaint.setTextAlign(Paint.Align.CENTER);
        edgeIconPaint.setFakeBoldText(true);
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

        // Draw subtle single-finger right-edge scroll zone guide
        if (prefs.isSingleFingerEdgeScroll()) {
            float edgeWidth = Math.max(38f * displayDensity, w * 0.16f);
            float edgeX = w - edgeWidth;

            if (isEdgeScrolling) {
                // Active glow background for edge scroll area
                edgeThumbPaint.setAlpha(35);
                canvas.drawRect(edgeX, 0, w, h, edgeThumbPaint);

                // Vertical accent track line
                edgeTrackPaint.setAlpha(200);
                edgeTrackPaint.setStrokeWidth(3f * displayDensity);
                canvas.drawLine(edgeX, 10 * displayDensity, edgeX, h - 10 * displayDensity, edgeTrackPaint);

                // Slider thumb pill following user's finger Y
                float thumbY = Math.max(30 * displayDensity, Math.min(h - 30 * displayDensity, touchIndicatorY));
                edgeThumbPaint.setAlpha(240);
                canvas.drawRoundRect(edgeX + 6 * displayDensity, thumbY - 24 * displayDensity,
                        w - 6 * displayDensity, thumbY + 24 * displayDensity,
                        10 * displayDensity, 10 * displayDensity, edgeThumbPaint);

                // Up / down chevron indicators
                edgeIconPaint.setAlpha(255);
                edgeIconPaint.setColor(ContextCompat.getColor(getContext(), R.color.bg_primary));
                canvas.drawText("▲", edgeX + edgeWidth / 2f, thumbY - 5 * displayDensity, edgeIconPaint);
                canvas.drawText("▼", edgeX + edgeWidth / 2f, thumbY + 16 * displayDensity, edgeIconPaint);
            } else {
                // Idle subtle edge guideline
                edgeTrackPaint.setAlpha(40);
                edgeTrackPaint.setStrokeWidth(1.5f * displayDensity);
                canvas.drawLine(edgeX, 20 * displayDensity, edgeX, h - 20 * displayDensity, edgeTrackPaint);
            }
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
                accumScrollDy = 0f;
                accumScrollDx = 0f;
                touchIndicatorX = startX;
                touchIndicatorY = startY;

                float edgeWidth = Math.max(38f * displayDensity, getWidth() * 0.16f);
                boolean isRightEdge = (startX >= (getWidth() - edgeWidth));

                if (isRightEdge && prefs.isSingleFingerEdgeScroll()) {
                    isEdgeScrolling = true;
                    isAwaitingDoubleTapDrag = false;
                    cancelPendingSingleTap();
                    haptics.click();
                } else {
                    isEdgeScrolling = false;
                    long sinceLastTap = touchStartTime - lastTapTime;
                    if (prefs.isDoubleTapDrag() && sinceLastTap <= DOUBLE_TAP_TIMEOUT_MS) {
                        isAwaitingDoubleTapDrag = true;
                        cancelPendingSingleTap();
                    } else {
                        isAwaitingDoubleTapDrag = false;
                    }
                }
                invalidate();
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (pointerCount == 2 && prefs.isTwoFingerScroll()) {
                    isTwoFingerScrolling = true;
                    isEdgeScrolling = false;
                    isAwaitingDoubleTapDrag = false;
                    accumScrollDy = 0f;
                    accumScrollDx = 0f;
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

                // 1. Single-finger edge swipe up and down (slow, precise, 0ms delay)
                if (isEdgeScrolling) {
                    float currY = event.getY(0);
                    float rawDy = currY - lastY;
                    lastY = currY;

                    float notchDist = MotionProcessor.getScrollNotchDistance(displayDensity, prefs);
                    accumScrollDy += rawDy;

                    if (Math.abs(accumScrollDy) >= notchDist) {
                        int notches = (int) (accumScrollDy / notchDist);
                        accumScrollDy -= notches * notchDist;
                        int wheelDelta = prefs.isNaturalScroll() ? -notches : notches;
                        dispatchMouse(MouseEventPacket.scroll(0, wheelDelta));
                        haptics.click();
                    }
                    return true;
                }

                // 2. Two-finger swipe up and down (smooth, slow, calibrated precision)
                if (pointerCount >= 2 && isTwoFingerScrolling) {
                    float midX = (event.getX(0) + event.getX(1)) / 2f;
                    float midY = (event.getY(0) + event.getY(1)) / 2f;
                    float rawDx = midX - lastTwoFingerX;
                    float rawDy = midY - lastTwoFingerY;
                    lastTwoFingerX = midX;
                    lastTwoFingerY = midY;

                    float notchDist = MotionProcessor.getScrollNotchDistance(displayDensity, prefs);
                    accumScrollDy += rawDy;
                    accumScrollDx += rawDx;

                    int notchY = 0;
                    int notchX = 0;

                    if (Math.abs(accumScrollDy) >= notchDist) {
                        notchY = (int) (accumScrollDy / notchDist);
                        accumScrollDy -= notchY * notchDist;
                    }

                    if (prefs.isHorizontalScroll() && Math.abs(accumScrollDx) >= notchDist * 1.25f) {
                        notchX = (int) (accumScrollDx / (notchDist * 1.25f));
                        accumScrollDx -= notchX * (notchDist * 1.25f);
                    }

                    if (notchY != 0 || notchX != 0) {
                        int sendY = prefs.isNaturalScroll() ? -notchY : notchY;
                        int sendX = notchX;
                        dispatchMouse(MouseEventPacket.scroll(sendX, sendY));
                        haptics.click();
                    }
                    return true;
                }

                // 3. Normal single-finger cursor glide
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

                if (isEdgeScrolling) {
                    isEdgeScrolling = false;
                    accumScrollDy = 0f;
                    return true;
                }

                if (isTwoFingerScrolling) {
                    isTwoFingerScrolling = false;
                    accumScrollDy = 0f;
                    accumScrollDx = 0f;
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
