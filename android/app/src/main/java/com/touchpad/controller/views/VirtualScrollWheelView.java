package com.touchpad.controller.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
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

public class VirtualScrollWheelView extends View {
    private PreferencesManager prefs;
    private HapticFeedbackHelper haptics;
    private WebSocketManager ws;
    private BluetoothController bt;

    private float lastY;
    private float scrollAccumulator = 0f;
    private float displayDensity = 1f;
    private boolean isTouching = false;
    private float touchY = -1f;

    private Paint stripPaint;
    private Paint tickPaint;
    private Paint thumbPaint;
    private Paint iconPaint;

    public VirtualScrollWheelView(Context context) {
        super(context);
        init(context);
    }

    public VirtualScrollWheelView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        prefs = new PreferencesManager(context);
        haptics = new HapticFeedbackHelper(context, prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(context);
        displayDensity = getResources().getDisplayMetrics().density;

        stripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        stripPaint.setColor(ContextCompat.getColor(context, R.color.bg_surface_elevated));
        stripPaint.setStyle(Paint.Style.FILL);

        tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        tickPaint.setStrokeWidth(2f * displayDensity);
        tickPaint.setAlpha(100);

        thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        thumbPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        thumbPaint.setStyle(Paint.Style.FILL);

        iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        iconPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        iconPaint.setTextSize(11f * displayDensity);
        iconPaint.setTextAlign(Paint.Align.CENTER);
        iconPaint.setFakeBoldText(true);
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

        // Background strip fill
        canvas.drawRoundRect(0, 0, w, h, 8f * displayDensity, 8f * displayDensity, stripPaint);

        // Draw tactile ribbed notches
        int numTicks = 14;
        float spacing = (float) h / (numTicks + 1);
        for (int i = 1; i <= numTicks; i++) {
            float y = i * spacing;
            tickPaint.setAlpha(i % 3 == 0 ? 180 : 80);
            float margin = i % 3 == 0 ? w * 0.18f : w * 0.32f;
            canvas.drawLine(margin, y, w - margin, y, tickPaint);
        }

        // Draw top & bottom scroll chevron hints
        iconPaint.setAlpha(120);
        canvas.drawText("▲", w / 2f, 18 * displayDensity, iconPaint);
        canvas.drawText("▼", w / 2f, h - 8 * displayDensity, iconPaint);

        // Draw active slider thumb when user is touching
        if (isTouching && touchY >= 0) {
            float clampedY = Math.max(30 * displayDensity, Math.min(h - 30 * displayDensity, touchY));
            thumbPaint.setAlpha(220);
            canvas.drawRoundRect(w * 0.12f, clampedY - 18 * displayDensity,
                    w * 0.88f, clampedY + 18 * displayDensity,
                    8 * displayDensity, 8 * displayDensity, thumbPaint);

            // Active glow dot in thumb center
            thumbPaint.setColor(ContextCompat.getColor(getContext(), R.color.bg_primary));
            thumbPaint.setAlpha(255);
            canvas.drawCircle(w / 2f, clampedY, 3f * displayDensity, thumbPaint);
            thumbPaint.setColor(ContextCompat.getColor(getContext(), R.color.accent_blue));
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                isTouching = true;
                lastY = event.getY();
                touchY = lastY;
                scrollAccumulator = 0f;
                haptics.click();
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                float currY = event.getY();
                float dy = currY - lastY;
                lastY = currY;
                touchY = currY;

                scrollAccumulator += dy;
                float notchDist = MotionProcessor.getScrollNotchDistance(displayDensity, prefs);

                if (Math.abs(scrollAccumulator) >= notchDist) {
                    int ticks = (int) (scrollAccumulator / notchDist);
                    scrollAccumulator -= ticks * notchDist;

                    int scrollVal = prefs.isNaturalScroll() ? -ticks : ticks;
                    haptics.click();
                    dispatchMouse(MouseEventPacket.scroll(0, scrollVal));
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                isTouching = false;
                scrollAccumulator = 0f;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }
}
