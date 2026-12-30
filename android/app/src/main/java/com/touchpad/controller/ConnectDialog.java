package com.touchpad.controller;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputLayout;
import com.touchpad.controller.model.ServerDevice;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.NetworkDiscovery;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.PreferencesManager;

import java.util.ArrayList;
import java.util.List;

public class ConnectDialog extends Dialog {
    private TabLayout tabLayout;
    private LinearLayout panelWifi;
    private LinearLayout panelBluetooth;
    private TextInputLayout tilPin;

    private EditText etIp;
    private EditText etPort;
    private EditText etPin;
    private MaterialButton btnScan;
    private MaterialButton btnConnect;
    private MaterialButton btnCancel;
    private RecyclerView rvServers;
    private RecyclerView rvBtDevices;

    private ServerAdapter serverAdapter;
    private BluetoothDeviceAdapter btAdapter;
    private final List<ServerDevice> serverList = new ArrayList<>();
    private final List<BluetoothDevice> btDeviceList = new ArrayList<>();
    private final PreferencesManager prefs;

    public ConnectDialog(@NonNull Context context) {
        super(context);
        this.prefs = new PreferencesManager(context);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_connect);

        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        tabLayout = findViewById(R.id.tab_connection_mode);
        panelWifi = findViewById(R.id.panel_wifi);
        panelBluetooth = findViewById(R.id.panel_bluetooth);
        tilPin = findViewById(R.id.til_server_pin);

        etIp = findViewById(R.id.et_server_ip);
        etPort = findViewById(R.id.et_server_port);
        etPin = findViewById(R.id.et_server_pin);
        btnScan = findViewById(R.id.btn_scan_network);
        btnConnect = findViewById(R.id.btn_connect_dialog);
        btnCancel = findViewById(R.id.btn_cancel_dialog);
        rvServers = findViewById(R.id.rv_servers);
        rvBtDevices = findViewById(R.id.rv_bt_devices);

        etIp.setText(prefs.getServerIp());
        etPort.setText(String.valueOf(prefs.getServerPort()));
        etPin.setText(prefs.getServerPin());

        setupTabs();
        setupWifiPanel();
        setupBluetoothPanel();

        btnCancel.setOnClickListener(v -> dismiss());
    }

    private void setupTabs() {
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int pos = tab.getPosition();
                panelWifi.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
                panelBluetooth.setVisibility(pos == 1 ? View.VISIBLE : View.GONE);
                tilPin.setVisibility(pos == 1 ? View.GONE : View.VISIBLE);
                btnConnect.setVisibility(pos == 1 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupWifiPanel() {
        rvServers.setLayoutManager(new LinearLayoutManager(getContext()));
        serverAdapter = new ServerAdapter(serverList, server -> {
            etIp.setText(server.getIp());
            etPort.setText(String.valueOf(server.getPort()));
        });
        rvServers.setAdapter(serverAdapter);

        btnScan.setOnClickListener(v -> {
            btnScan.setText(R.string.searching_network);
            btnScan.setEnabled(false);
            serverList.clear();
            serverAdapter.notifyDataSetChanged();

            NetworkDiscovery.discoverServers(getContext(), new NetworkDiscovery.DiscoveryCallback() {
                @Override
                public void onServerFound(ServerDevice server) {
                    serverList.add(server);
                    serverAdapter.notifyItemInserted(serverList.size() - 1);
                }

                @Override
                public void onScanFinished(List<ServerDevice> servers) {
                    btnScan.setText(R.string.auto_discover);
                    btnScan.setEnabled(true);
                    if (servers.isEmpty()) {
                        Toast.makeText(getContext(), R.string.no_servers_found, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        });

        btnConnect.setOnClickListener(v -> {
            String ip = etIp.getText().toString().trim();
            String portStr = etPort.getText().toString().trim();
            String pin = etPin.getText().toString().trim();

            if (ip.isEmpty()) {
                Toast.makeText(getContext(), "Please enter an IP address", Toast.LENGTH_SHORT).show();
                return;
            }

            int port = 8765;
            try {
                port = Integer.parseInt(portStr);
            } catch (Exception ignored) {}

            prefs.setServerIp(ip);
            prefs.setServerPort(port);
            prefs.setServerPin(pin);

            WebSocketManager.getInstance().connect(ip, port, pin);
            dismiss();
        });
    }



    private LinearLayout layoutBtStatusBanner;
    private TextView tvBtCurrentConnected;
    private TextView tvBtHidStatus;
    private MaterialButton btnDisconnectActiveBt;
    private MaterialButton btnRefreshBtDevices;
    private TextView tvNoBtDevices;
    private MaterialButton btnMakeDiscoverable;
    private MaterialButton btnOpenBtSettings;
    private MaterialButton btnBtDiagnostics;

    private void setupBluetoothPanel() {
        rvBtDevices.setLayoutManager(new LinearLayoutManager(getContext()));
        BluetoothController bt = BluetoothController.getInstance(getContext());

        layoutBtStatusBanner = findViewById(R.id.layout_bt_status_banner);
        tvBtCurrentConnected = findViewById(R.id.tv_bt_current_connected);
        tvBtHidStatus = findViewById(R.id.tv_bt_hid_status);
        btnDisconnectActiveBt = findViewById(R.id.btn_disconnect_active_bt);
        btnRefreshBtDevices = findViewById(R.id.btn_refresh_bt_devices);
        tvNoBtDevices = findViewById(R.id.tv_no_bt_devices);
        btnMakeDiscoverable = findViewById(R.id.btn_make_discoverable);
        btnOpenBtSettings = findViewById(R.id.btn_open_bt_settings);
        btnBtDiagnostics = findViewById(R.id.btn_bt_diagnostics);

        BluetoothController.BluetoothListener dialogBtListener = new BluetoothController.BluetoothListener() {
            @Override
            public void onBluetoothConnected(String deviceName, boolean isHid) {
                refreshBtDevices();
            }

            @Override
            public void onBluetoothDisconnected() {
                refreshBtDevices();
            }

            @Override
            public void onBluetoothStateChanged(String state) {
                refreshBtDevices();
            }
        };
        bt.addListener(dialogBtListener);
        setOnDismissListener(dialog -> bt.removeListener(dialogBtListener));

        btAdapter = new BluetoothDeviceAdapter(btDeviceList, device -> {
            String name = getSafeDeviceName(device);
            Toast.makeText(getContext(), "Connecting to " + name + "...", Toast.LENGTH_SHORT).show();
            bt.connectToDevice(device);
            dismiss();
        });
        rvBtDevices.setAdapter(btAdapter);

        if (btnRefreshBtDevices != null) {
            btnRefreshBtDevices.setOnClickListener(v -> {
                Toast.makeText(getContext(), "Refreshing Bluetooth devices...", Toast.LENGTH_SHORT).show();
                bt.initProfileProxy();
                refreshBtDevices();
            });
        }

        if (btnMakeDiscoverable != null) {
            btnMakeDiscoverable.setOnClickListener(v -> {
                Toast.makeText(getContext(), "Phone is discoverable. You can also connect from PC Bluetooth settings.", Toast.LENGTH_LONG).show();
                bt.makeDiscoverable(getContext(), 120);
            });
        }

        if (btnOpenBtSettings != null) {
            btnOpenBtSettings.setOnClickListener(v -> bt.openBluetoothSettings(getContext()));
        }

        if (btnBtDiagnostics != null) {
            btnBtDiagnostics.setOnClickListener(v -> {
                new androidx.appcompat.app.AlertDialog.Builder(getContext())
                        .setTitle("Bluetooth HID Diagnostics")
                        .setMessage(bt.getDiagnosticsSummary())
                        .setPositiveButton("OK", null)
                        .setNeutralButton("Reset HID", (d, w) -> {
                            bt.forceResetHidRegistration(this::refreshBtDevices);
                        })
                        .show();
            });
        }

        if (btnDisconnectActiveBt != null) {
            btnDisconnectActiveBt.setOnClickListener(v -> {
                bt.disconnect();
                if (layoutBtStatusBanner != null) layoutBtStatusBanner.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Bluetooth disconnected", Toast.LENGTH_SHORT).show();
                refreshBtDevices();
            });
        }

        refreshBtDevices();
    }

    private void refreshBtDevices() {
        BluetoothController bt = BluetoothController.getInstance(getContext());
        if (bt.hasConnectPermission()) {
            bt.initProfileProxy();
        }

        if (tvBtHidStatus != null) {
            tvBtHidStatus.setText("HID Status: " + bt.getHidStateDisplayText());
        }

        if (layoutBtStatusBanner != null && tvBtCurrentConnected != null) {
            if (bt.isConnected()) {
                layoutBtStatusBanner.setVisibility(View.VISIBLE);
                String devName = bt.getConnectedDeviceName();
                tvBtCurrentConnected.setText("Connected: " + (devName != null ? devName : "Host"));
            } else {
                layoutBtStatusBanner.setVisibility(View.GONE);
            }
        }

        btDeviceList.clear();
        if (bt.isBluetoothSupported() && bt.isBluetoothEnabled()) {
            btDeviceList.addAll(bt.getPairedDevices());
        }
        if (btAdapter != null) {
            btAdapter.notifyDataSetChanged();
        }
        if (tvNoBtDevices != null) {
            tvNoBtDevices.setVisibility(btDeviceList.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private static String getSafeDeviceName(BluetoothDevice device) {
        if (device == null) return "Unknown Device";
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) return name;
        } catch (SecurityException ignored) {}
        try {
            return device.getAddress();
        } catch (Exception ignored) {}
        return "Bluetooth Device";
    }

    private static class ServerAdapter extends RecyclerView.Adapter<ServerAdapter.ViewHolder> {
        interface OnClickListener { void onClick(ServerDevice server); }
        private final List<ServerDevice> items;
        private final OnClickListener listener;

        ServerAdapter(List<ServerDevice> items, OnClickListener listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_discovered_server, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            ServerDevice server = items.get(position);
            holder.tvName.setText(server.getName());
            holder.tvAddress.setText(server.getAddress());
            holder.itemView.setOnClickListener(v -> listener.onClick(server));
        }

        @Override
        public int getItemCount() { return items.size(); }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvName, tvAddress;
            ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tv_server_name);
                tvAddress = itemView.findViewById(R.id.tv_server_address);
            }
        }
    }

    private static class BluetoothDeviceAdapter extends RecyclerView.Adapter<BluetoothDeviceAdapter.ViewHolder> {
        interface OnClickListener { void onClick(BluetoothDevice device); }
        private final List<BluetoothDevice> items;
        private final OnClickListener listener;

        BluetoothDeviceAdapter(List<BluetoothDevice> items, OnClickListener listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_discovered_server, parent, false);
            return new ViewHolder(v);
        }

        @SuppressLint("MissingPermission")
        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            BluetoothDevice device = items.get(position);
            String name = getSafeDeviceName(device);
            String address = "Bluetooth Paired";
            try {
                if (device.getAddress() != null) address = device.getAddress();
            } catch (Exception ignored) {}

            holder.tvIcon.setText("📶");
            holder.tvName.setText(name);
            holder.tvAddress.setText(address);
            holder.itemView.setOnClickListener(v -> listener.onClick(device));
        }

        @Override
        public int getItemCount() { return items.size(); }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvIcon, tvName, tvAddress;
            ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvIcon = itemView.findViewById(R.id.tv_device_icon);
                tvName = itemView.findViewById(R.id.tv_server_name);
                tvAddress = itemView.findViewById(R.id.tv_server_address);
            }
        }
    }
}
