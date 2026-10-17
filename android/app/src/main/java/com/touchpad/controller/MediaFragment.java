package com.touchpad.controller;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.model.MediaEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

public class MediaFragment extends Fragment {
    private HapticFeedbackHelper haptics;
    private PreferencesManager prefs;
    private WebSocketManager ws;
    private BluetoothController bt;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_media, container, false);

        prefs = new PreferencesManager(requireContext());
        haptics = new HapticFeedbackHelper(requireContext(), prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(requireContext());

        bindMediaAction(root, R.id.btn_vol_down, "volume_down");
        bindMediaAction(root, R.id.btn_vol_mute, "mute");
        bindMediaAction(root, R.id.btn_vol_up, "volume_up");

        bindMediaAction(root, R.id.btn_media_prev, "prev");
        bindMediaAction(root, R.id.btn_media_play_pause, "play_pause");
        bindMediaAction(root, R.id.btn_media_next, "next");
        bindMediaAction(root, R.id.btn_media_stop, "stop");

        return root;
    }

    private void bindMediaAction(View root, int viewId, String action) {
        Button btn = root.findViewById(viewId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                haptics.click();
                MediaEventPacket packet = MediaEventPacket.create(action);
                boolean wsOk = ws.isConnected();
                boolean btOk = bt.isConnected();
                if (wsOk) ws.sendMediaEvent(packet);
                if (btOk) bt.sendMediaEvent(packet);
                if (!wsOk && !btOk) {
                    android.widget.Toast.makeText(requireContext(), "🔴 Not connected to PC", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        }
    }
}
