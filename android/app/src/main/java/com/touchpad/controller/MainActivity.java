package com.touchpad.controller;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.touchpad.controller.model.ServerDevice;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.NetworkDiscovery;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.service.ConnectionService;
import com.touchpad.controller.util.PreferencesManager;

import com.touchpad.controller.views.FloatingCursorView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements WebSocketManager.ConnectionListener, BluetoothController.BluetoothListener {
    private static final String TAG = "MainActivity";
    private static final int PERMISSION_REQ_CODE = 101;

    private View statusDot;
    private TextView statusText;
    private TextView latencyText;
    private MaterialButton btnConnectHeader;
    private ImageButton btnSettingsHeader;
    private ViewPager2 viewPager;
    private BottomNavigationView bottomNav;
    private FloatingCursorView floatingCursorView;

    private PreferencesManager prefs;
    private WebSocketManager ws;
    private BluetoothController bt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PreferencesManager(this);
        ws = WebSocketManager.getInstance();
        ws.setConnectionListener(this);

        bt = BluetoothController.getInstance(this);
        bt.setListener(this);

        checkPermissions();
        if (bt.hasConnectPermission()) {
            bt.initProfileProxy();
        }
        initViews();
        setupNavigation();
        autoConnect();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQ_CODE) {
            if (bt != null && bt.hasConnectPermission()) {
                Log.d(TAG, "Bluetooth permission granted; initializing HID profile proxy");
                bt.initProfileProxy();
            } else {
                Toast.makeText(this, "Bluetooth permission is required for wireless mouse/keyboard mode.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void autoConnect() {
        if (ws.isConnected()) return;

        String savedIp = prefs.getServerIp();
        if (savedIp != null && !savedIp.isEmpty() && !savedIp.equals("192.168.1.100")) {
            ws.connect(savedIp, prefs.getServerPort(), prefs.getServerPin());
        }

        NetworkDiscovery.discoverServers(this, new NetworkDiscovery.DiscoveryCallback() {
            @Override
            public void onServerFound(ServerDevice server) {
                if (!ws.isConnected()) {
                    prefs.setServerIp(server.getIp());
                    prefs.setServerPort(server.getPort());
                    ws.connect(server.getIp(), server.getPort(), prefs.getServerPin());
                }
            }

            @Override
            public void onScanFinished(List<ServerDevice> servers) {}
        });
    }

    private void checkPermissions() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), PERMISSION_REQ_CODE);
        }
    }

    private void initViews() {
        statusDot = findViewById(R.id.status_dot);
        statusText = findViewById(R.id.status_text);
        latencyText = findViewById(R.id.latency_text);
        btnConnectHeader = findViewById(R.id.btn_connect_header);
        btnSettingsHeader = findViewById(R.id.btn_settings_header);
        viewPager = findViewById(R.id.view_pager);
        bottomNav = findViewById(R.id.bottom_navigation);
        floatingCursorView = findViewById(R.id.floating_cursor_view);

        btnConnectHeader.setOnClickListener(v -> {
            if (ws.isConnected() || bt.isConnected()) {
                ConnectionService.stop(this);
                ws.disconnect();
                bt.disconnect();
            } else {
                new ConnectDialog(this).show();
            }
        });

        findViewById(R.id.status_badge).setOnClickListener(v -> new ConnectDialog(this).show());

        btnSettingsHeader.setOnClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class));
        });
    }

    private void setupNavigation() {
        viewPager.setAdapter(new FragmentStateAdapter(this) {
            @NonNull
            @Override
            public Fragment createFragment(int position) {
                switch (position) {
                    case 0: return new TouchpadFragment();
                    case 1: return new KeyboardFragment();
                    case 2: return new MediaFragment();
                    case 3: return new PresentationFragment();
                    default: return new TouchpadFragment();
                }
            }

            @Override
            public int getItemCount() {
                return 4;
            }
        });

        viewPager.setUserInputEnabled(false);

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                switch (position) {
                    case 0: bottomNav.setSelectedItemId(R.id.nav_touchpad); break;
                    case 1: bottomNav.setSelectedItemId(R.id.nav_keyboard); break;
                    case 2: bottomNav.setSelectedItemId(R.id.nav_media); break;
                    case 3: bottomNav.setSelectedItemId(R.id.nav_presentation); break;
                }
                updateFloatingCursorVisibility(position);
            }
        });

        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_touchpad) {
                viewPager.setCurrentItem(0, false);
                return true;
            } else if (itemId == R.id.nav_keyboard) {
                viewPager.setCurrentItem(1, false);
                return true;
            } else if (itemId == R.id.nav_media) {
                viewPager.setCurrentItem(2, false);
                return true;
            } else if (itemId == R.id.nav_presentation) {
                viewPager.setCurrentItem(3, false);
                return true;
            }
            return false;
        });
    }

    private void updateFloatingCursorVisibility(int position) {
        if (floatingCursorView == null) return;
        if (position == 0) {
            // Touchpad screen already active -> hide floating cursor
            floatingCursorView.animate()
                    .alpha(0f)
                    .scaleX(0.5f)
                    .scaleY(0.5f)
                    .setDuration(180)
                    .withEndAction(() -> floatingCursorView.setVisibility(View.GONE))
                    .start();
        } else {
            // Keyboard (1), Media (2), Slides (3) -> show floating cursor
            floatingCursorView.setVisibility(View.VISIBLE);
            floatingCursorView.setScaleX(0.5f);
            floatingCursorView.setScaleY(0.5f);
            floatingCursorView.setAlpha(0f);
            floatingCursorView.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .start();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshConnectionUi();
    }

    private void refreshConnectionUi() {
        if (ws.isConnected()) {
            statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_connected));
            statusText.setText(prefs.getServerIp() != null ? prefs.getServerIp() : "Connected");
            statusText.setTextColor(ContextCompat.getColor(this, R.color.status_connected));
            btnConnectHeader.setText(R.string.disconnect);
            btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.btn_danger));
            latencyText.setVisibility(View.VISIBLE);
        } else if (bt.isConnected()) {
            statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.accent_blue));
            statusText.setText("📶 Bluetooth Mouse");
            statusText.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
            btnConnectHeader.setText(R.string.disconnect);
            btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.btn_danger));
            latencyText.setVisibility(View.GONE);
        } else {
            statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_disconnected));
            statusText.setText(R.string.disconnected);
            statusText.setTextColor(ContextCompat.getColor(this, R.color.status_disconnected));
            btnConnectHeader.setText(R.string.connect);
            btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
            latencyText.setVisibility(View.GONE);
        }
    }

    @Override
    public void onConnected(String serverName) {
        ConnectionService.start(this, "Wi-Fi: " + serverName);
        statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_connected));
        statusText.setText(serverName);
        statusText.setTextColor(ContextCompat.getColor(this, R.color.status_connected));
        btnConnectHeader.setText(R.string.disconnect);
        btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.btn_danger));
        latencyText.setVisibility(View.VISIBLE);
        Toast.makeText(this, "🟢 Connected to " + serverName, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDisconnected(String reason) {
        if (!bt.isConnected()) {
            ConnectionService.stop(this);
            statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_disconnected));
            statusText.setText(R.string.disconnected);
            statusText.setTextColor(ContextCompat.getColor(this, R.color.status_disconnected));
            btnConnectHeader.setText(R.string.connect);
            btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
            latencyText.setVisibility(View.GONE);
        }
    }

    @Override
    public void onConnecting() {
        statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_connecting));
        statusText.setText(R.string.connecting);
        statusText.setTextColor(ContextCompat.getColor(this, R.color.status_connecting));
        latencyText.setVisibility(View.GONE);
    }

    @Override
    public void onLatencyUpdated(int latencyMs) {
        latencyText.setText(latencyMs + " ms");
    }

    @Override
    public void onError(String error) {
        Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
    }

    // Bluetooth callbacks
    @Override
    public void onBluetoothConnected(String deviceName, boolean isHid) {
        if (bt.hasConnectPermission()) {
            try {
                ConnectionService.start(this, "Bluetooth: " + (deviceName != null ? deviceName : "Mouse"));
            } catch (Exception e) {
                Log.e(TAG, "Failed to start ConnectionService: " + e.getMessage());
            }
        }
        statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.accent_blue));
        statusText.setText("📶 " + (deviceName != null ? deviceName : "Bluetooth Mouse"));
        statusText.setTextColor(ContextCompat.getColor(this, R.color.accent_blue));
        btnConnectHeader.setText(R.string.disconnect);
        btnConnectHeader.setTextColor(ContextCompat.getColor(this, R.color.btn_danger));
        latencyText.setVisibility(View.GONE);
        Toast.makeText(this, isHid
                ? "Bluetooth HID Connected: " + deviceName
                : "Bluetooth SPP Connected (requires receiver app): " + deviceName, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBluetoothDisconnected() {
        if (!ws.isConnected()) {
            ConnectionService.stop(this);
            onDisconnected("Bluetooth Disconnected");
            if (bt.getHidState() == BluetoothController.HidState.ERROR) {
                Toast.makeText(this, bt.getLastError(), Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onBluetoothStateChanged(String state) {
        Log.d(TAG, "Bluetooth state: " + state);
        runOnUiThread(() -> {
            if (!bt.isConnected() && !ws.isConnected()) {
                statusText.setText(state != null ? state : getString(R.string.disconnected));
                if (state != null && state.toLowerCase().contains("connecting")) {
                    statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_connecting));
                } else if (state != null && (state.toLowerCase().contains("failed") || state.toLowerCase().contains("ready"))) {
                    statusDot.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_disconnected));
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bt.removeListener(this);
        // Do not disconnect if user is simply switching apps or rotating screen
        if (isFinishing() && !ConnectionService.isServiceRunning()) {
            ws.disconnect();
            bt.disconnect();
        }
    }
}
