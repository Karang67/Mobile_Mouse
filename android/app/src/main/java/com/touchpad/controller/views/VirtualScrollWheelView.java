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
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

public class VirtualScrollWheelView extends View {
    private PreferencesManager prefs;
    private HapticFeedbackHelper haptics;
    private WebSocketManager ws;

    private float lastY;
    private float scrollAccumulator = 0;
    private static final float SCROLL_TICK_DISTANCE = 18f;

    private Paint stripPaint;
    private Paint tickPaint;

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

        stripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        stripPaint.setColor(ContextCompat.getColor(context, R.color.bg_surface_elevated));
        stripPaint.setStyle(Paint.Style.FILL);

        tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setColor(ContextCompat.getColor(context, R.color.accent_blue));
        tickPaint.setStrokeWidth(2f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();

        // Draw tactile ribs/grooves
        int numTicks = 12;
        float spacing = (float) h / (numTicks + 1);
        for (int i = 1; i <= numTicks; i++) {
            float y = i * spacing;
            canvas.drawLine(w * 0.25f, y, w * 0.75f, y, tickPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                lastY = event.getY();
                scrollAccumulator = 0;
                break;

            case MotionEvent.ACTION_MOVE:
                float currY = event.getY();
                float dy = currY - lastY;
                lastY = currY;

                scrollAccumulator += dy;

                if (Math.abs(scrollAccumulator) >= SCROLL_TICK_DISTANCE) {
                    int ticks = (int) (scrollAccumulator / SCROLL_TICK_DISTANCE);
                    scrollAccumulator -= ticks * SCROLL_TICK_DISTANCE;

                    int scrollVal = prefs.isNaturalScroll() ? ticks : -ticks;
                    haptics.click();
                    ws.sendMouseEvent(MouseEventPacket.scroll(0, scrollVal));
                }
                break;
        }
        return true;
    }
}
