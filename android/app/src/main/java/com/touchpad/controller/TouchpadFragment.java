package com.touchpad.controller;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.engine.MotionProcessor;
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;
import com.touchpad.controller.views.TouchpadSurfaceView;

public class TouchpadFragment extends Fragment {
    private TouchpadSurfaceView touchpadSurface;
    private View scrollBarView;
    private MaterialButton btnClickLock;
    private Button btnLeftClick;
    private Button btnRightClick;

    private boolean isClickLocked = false;
    private HapticFeedbackHelper haptics;
    private PreferencesManager prefs;
    private WebSocketManager ws;
    private BluetoothController bt;

    // Scrollbar strip state
    private float lastScrollY = 0;
    private float accumScrollDy = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_touchpad, container, false);

        prefs = new PreferencesManager(requireContext());
        haptics = new HapticFeedbackHelper(requireContext(), prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(requireContext());

        touchpadSurface = root.findViewById(R.id.touchpad_surface);
        scrollBarView = root.findViewById(R.id.scroll_bar_view);
        btnClickLock = root.findViewById(R.id.btn_click_lock);
        btnLeftClick = root.findViewById(R.id.btn_left_click);
        btnRightClick = root.findViewById(R.id.btn_right_click);

        setupClickLock();
        setupMouseButtons();
        setupScrollBar();

        return root;
    }

    private void setupScrollBar() {
        scrollBarView.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    lastScrollY = event.getY();
                    accumScrollDy = 0;
                    haptics.click();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float currY = event.getY();
                    float rawDy = currY - lastScrollY;
                    lastScrollY = currY;

                    MotionProcessor.MotionResult res = MotionProcessor.processScrollMotion(0, rawDy, prefs);
                    accumScrollDy += res.dy;
                    int step = Math.round(accumScrollDy);
                    if (step != 0) {
                        accumScrollDy -= step;
                        dispatchMouse(MouseEventPacket.scroll(0, step));
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    return true;
            }
            return true;
        });
    }

    private void dispatchMouse(MouseEventPacket packet) {
        if (ws.isConnected()) ws.sendMouseEvent(packet);
        if (bt.isConnected()) bt.sendMouseEvent(packet);
    }

    private void setupClickLock() {
        btnClickLock.setOnClickListener(v -> {
            isClickLocked = !isClickLocked;
            touchpadSurface.setClickLocked(isClickLocked);
            haptics.heavy();

            if (isClickLocked) {
                btnClickLock.setText(R.string.btn_click_locked);
                btnClickLock.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_blue));
                btnClickLock.setStrokeColorResource(R.color.accent_blue);
                dispatchMouse(MouseEventPacket.buttonDown("left"));
            } else {
                btnClickLock.setText(R.string.btn_click_lock);
                btnClickLock.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
                btnClickLock.setStrokeColorResource(R.color.border_subtle);
                dispatchMouse(MouseEventPacket.buttonUp("left"));
            }
        });
    }

    private void setupMouseButtons() {
        btnLeftClick.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    haptics.click();
                    dispatchMouse(MouseEventPacket.buttonDown("left"));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (!isClickLocked) {
                        dispatchMouse(MouseEventPacket.buttonUp("left"));
                    }
                    return true;
            }
            return true;
        });

        btnRightClick.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    haptics.click();
                    dispatchMouse(MouseEventPacket.buttonDown("right"));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    dispatchMouse(MouseEventPacket.buttonUp("right"));
                    return true;
            }
            return true;
        });
    }
}
