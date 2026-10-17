package com.touchpad.controller;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.model.PresentationEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

import java.util.Locale;

public class PresentationFragment extends Fragment {
    private TextView tvTimer;
    private MaterialButton btnTimerToggle;
    private MaterialButton btnTimerReset;

    private boolean isTimerRunning = false;
    private long timerSeconds = 0;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;

    private HapticFeedbackHelper haptics;
    private PreferencesManager prefs;
    private WebSocketManager ws;
    private BluetoothController bt;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_presentation, container, false);

        prefs = new PreferencesManager(requireContext());
        haptics = new HapticFeedbackHelper(requireContext(), prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(requireContext());

        tvTimer = root.findViewById(R.id.tv_presentation_timer);
        btnTimerToggle = root.findViewById(R.id.btn_timer_toggle);
        btnTimerReset = root.findViewById(R.id.btn_timer_reset);

        setupTimer();
        setupPresentationButtons(root);

        return root;
    }

    private void setupTimer() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (isTimerRunning) {
                    timerSeconds++;
                    updateTimerText();
                    timerHandler.postDelayed(this, 1000);
                }
            }
        };

        btnTimerToggle.setOnClickListener(v -> {
            isTimerRunning = !isTimerRunning;
            if (isTimerRunning) {
                btnTimerToggle.setText(R.string.timer_pause);
                timerHandler.post(timerRunnable);
            } else {
                btnTimerToggle.setText(R.string.timer_start);
                timerHandler.removeCallbacks(timerRunnable);
            }
        });

        btnTimerReset.setOnClickListener(v -> {
            isTimerRunning = false;
            timerSeconds = 0;
            btnTimerToggle.setText(R.string.timer_start);
            timerHandler.removeCallbacks(timerRunnable);
            updateTimerText();
        });
    }

    private void updateTimerText() {
        long hrs = timerSeconds / 3600;
        long mins = (timerSeconds % 3600) / 60;
        long secs = timerSeconds % 60;
        tvTimer.setText(String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs));
    }

    private void setupPresentationButtons(View root) {
        bindPresentationAction(root, R.id.btn_slide_next, "next");
        bindPresentationAction(root, R.id.btn_slide_prev, "prev");
        bindPresentationAction(root, R.id.btn_slide_start, "fullscreen");
        bindPresentationAction(root, R.id.btn_slide_exit, "exit");
        bindPresentationAction(root, R.id.btn_slide_black, "blank");
        bindPresentationAction(root, R.id.btn_slide_white, "white");
    }

    private void bindPresentationAction(View root, int viewId, String action) {
        Button btn = root.findViewById(viewId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                haptics.heavy();
                PresentationEventPacket packet = PresentationEventPacket.create(action);
                if (ws.isConnected()) ws.sendPresentationEvent(packet);
                if (bt.isConnected()) bt.sendPresentationEvent(packet);
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        timerHandler.removeCallbacks(timerRunnable);
    }
}
