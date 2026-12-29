package com.touchpad.controller;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.touchpad.controller.engine.HapticFeedbackHelper;
import com.touchpad.controller.model.KeyboardEventPacket;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;
import com.touchpad.controller.util.BiometricUnlockHelper;
import com.touchpad.controller.util.PreferencesManager;

import java.text.NumberFormat;
import java.util.Locale;

public class KeyboardFragment extends Fragment implements BluetoothController.BluetoothListener {
    private static final String TAG = "KeyboardFragment";

    // Mode Switcher
    private MaterialButton btnModeLiveKeyboard;
    private MaterialButton btnModeAutoTyper;
    private LinearLayout layoutLiveKeyboardMode;
    private LinearLayout layoutAutoTyperMode;

    // --- MODE 1: LIVE KEYBOARD VIEWS ---
    private EditText etLiveType;
    private MaterialButton btnClearText;
    private MaterialButton btnSendEnter;
    private boolean isInternalTextUpdate = false;

    // --- MODE 2: AUTO-TYPER VIEWS ---
    private ImageButton btnHelpHeader;
    private ImageButton btnDebugHeader;

    private View dotConnectionStatus;
    private TextView badgeBtStatus;
    private TextView badgeHidStatus;
    private TextView tvConnectedDeviceName;
    private MaterialButton btnDisconnectBt;
    private SwitchMaterial switchKeepAlive;
    private SwitchMaterial switchAutoReconnect;

    private MaterialButton btnPasteClipboard;
    private EditText etCodeEditor;
    private TextView tvTotalCharacters;
    private TextView tvTotalWords;

    private TextView tvSpeedReadout;
    private SeekBar seekbarTypingSpeed;
    private Button btnPreset5Cps;
    private Button btnPreset10Cps;
    private Button btnPreset20Cps;
    private SwitchMaterial switchHumanVariation;

    private TextView badgeTypingStatus;
    private TextView tvProgressCharacters;
    private TextView tvProgressPercent;
    private ProgressBar pbTypingProgress;
    private TextView tvActualSpeed;
    private TextView tvRemainingTime;
    private MaterialButton btnActionStartPause;
    private MaterialButton btnActionStop;
    private MaterialButton btnEmergencyStop;

    // Helpers
    private HapticFeedbackHelper haptics;
    private PreferencesManager prefs;
    private WebSocketManager ws;
    private BluetoothController bt;
    private final NumberFormat numFormat = NumberFormat.getNumberInstance(Locale.US);

    private int currentSpeedCps = 65;
    private enum TyperState { IDLE, TYPING, PAUSED, COMPLETED }
    private TyperState currentState = TyperState.IDLE;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_keyboard, container, false);

        prefs = new PreferencesManager(requireContext());
        haptics = new HapticFeedbackHelper(requireContext(), prefs);
        ws = WebSocketManager.getInstance();
        bt = BluetoothController.getInstance(requireContext());
        bt.addListener(this);

        initModeSwitcher(root);

        // Setup Mode 1: Live Keyboard (100% restored)
        setupLiveTyping(root);
        setupSpecialKeys(root);
        setupShortcuts(root);
        setupBiometricUnlock(root);

        // Setup Mode 2: Auto-Typer
        initAutoTyperViews(root);
        setupConnectionCard();
        setupTextEditor();
        setupSpeedControls();
        setupTyperControls();

        updateConnectionUi();

        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        updateConnectionUi();
    }

    private void initModeSwitcher(View root) {
        btnModeLiveKeyboard = root.findViewById(R.id.btn_mode_live_keyboard);
        btnModeAutoTyper = root.findViewById(R.id.btn_mode_auto_typer);
        layoutLiveKeyboardMode = root.findViewById(R.id.layout_live_keyboard_mode);
        layoutAutoTyperMode = root.findViewById(R.id.layout_auto_typer_mode);

        btnModeLiveKeyboard.setOnClickListener(v -> {
            haptics.click();
            showLiveKeyboardMode();
        });

        btnModeAutoTyper.setOnClickListener(v -> {
            haptics.click();
            showAutoTyperMode();
        });
    }

    private void showLiveKeyboardMode() {
        layoutLiveKeyboardMode.setVisibility(View.VISIBLE);
        layoutAutoTyperMode.setVisibility(View.GONE);

        btnModeLiveKeyboard.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_blue)));
        btnModeLiveKeyboard.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

        btnModeAutoTyper.setBackgroundTintList(ColorStateList.valueOf(android.R.color.transparent));
        btnModeAutoTyper.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
    }

    private void showAutoTyperMode() {
        layoutLiveKeyboardMode.setVisibility(View.GONE);
        layoutAutoTyperMode.setVisibility(View.VISIBLE);

        btnModeAutoTyper.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_blue)));
        btnModeAutoTyper.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

        btnModeLiveKeyboard.setBackgroundTintList(ColorStateList.valueOf(android.R.color.transparent));
        btnModeLiveKeyboard.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));

        updateConnectionUi();
    }

    // =========================================================
    // MODE 1: ORIGINAL LIVE TYPING, KEYS, & SHORTCUTS (INTACT)
    // =========================================================

    private void setupLiveTyping(View root) {
        etLiveType = root.findViewById(R.id.et_live_type);
        btnClearText = root.findViewById(R.id.btn_clear_text);
        btnSendEnter = root.findViewById(R.id.btn_send_enter);

        if (etLiveType != null) {
            etLiveType.addTextChangedListener(new TextWatcher() {
                private int previousLength = 0;

                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                    previousLength = s.length();
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (isInternalTextUpdate) return;

                    if (count > 0) {
                        CharSequence added = s.subSequence(start, start + count);
                        dispatchKeyboard(KeyboardEventPacket.typeText(added.toString()));
                    } else if (before > 0) {
                        for (int i = 0; i < before; i++) {
                            dispatchKeyboard(KeyboardEventPacket.keyTap("backspace"));
                        }
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnClearText != null) {
            btnClearText.setOnClickListener(v -> {
                isInternalTextUpdate = true;
                if (etLiveType != null) etLiveType.setText("");
                isInternalTextUpdate = false;
            });
        }

        if (btnSendEnter != null) {
            btnSendEnter.setOnClickListener(v -> {
                haptics.click();
                dispatchKeyboard(KeyboardEventPacket.keyTap("enter"));
            });
        }
    }

    private void setupSpecialKeys(View root) {
        bindKeyTap(root, R.id.btn_key_esc, "esc");
        bindKeyTap(root, R.id.btn_key_tab, "tab");
        bindKeyTap(root, R.id.btn_key_win, "win");
        bindKeyTap(root, R.id.btn_key_backspace, "backspace");

        bindKeyTap(root, R.id.btn_key_ctrl, "ctrl");
        bindKeyTap(root, R.id.btn_key_alt, "alt");
        bindKeyTap(root, R.id.btn_key_shift, "shift");
        bindKeyTap(root, R.id.btn_key_del, "delete");

        bindKeyTap(root, R.id.btn_arrow_left, "left");
        bindKeyTap(root, R.id.btn_arrow_up, "up");
        bindKeyTap(root, R.id.btn_arrow_down, "down");
        bindKeyTap(root, R.id.btn_arrow_right, "right");
    }

    private void setupShortcuts(View root) {
        // Row 1: Alt+Tab, Win+L, Alt+F5
        bindDirectShortcut(root, R.id.btn_shortcut_alt_tab, new String[]{"alt", "tab"});
        bindDirectShortcut(root, R.id.btn_shortcut_win_l, new String[]{"win", "l"});
        bindDirectShortcut(root, R.id.btn_shortcut_alt_f5, new String[]{"alt", "f5"});

        // Row 2: Win+D, Ctrl+W, Task Manager
        bindDirectShortcut(root, R.id.btn_shortcut_win_d, new String[]{"win", "d"});
        bindDirectShortcut(root, R.id.btn_shortcut_ctrl_w, new String[]{"ctrl", "w"});
        bindDirectShortcut(root, R.id.btn_shortcut_task_mgr, new String[]{"ctrl", "shift", "esc"});

        // Row 3: Ctrl+C, Ctrl+V, Ctrl+Z
        bindDirectShortcut(root, R.id.btn_shortcut_copy, new String[]{"ctrl", "c"});
        bindDirectShortcut(root, R.id.btn_shortcut_paste, new String[]{"ctrl", "v"});
        bindDirectShortcut(root, R.id.btn_shortcut_undo, new String[]{"ctrl", "z"});

        // Row 4: Ctrl+A, Alt+F4, F5 Refresh
        bindDirectShortcut(root, R.id.btn_shortcut_select_all, new String[]{"ctrl", "a"});
        bindDirectShortcut(root, R.id.btn_shortcut_alt_f4, new String[]{"alt", "f4"});
        bindKeyTap(root, R.id.btn_shortcut_f5, "f5");
    }

    private void setupBiometricUnlock(View root) {
        Button btnSetupPin = root.findViewById(R.id.btn_setup_laptop_pin);
        Button btnUnlock = root.findViewById(R.id.btn_biometric_unlock);

        if (btnSetupPin != null) {
            btnSetupPin.setOnClickListener(v -> {
                haptics.click();
                BiometricUnlockHelper.showSetPinDialog(requireActivity(), () -> {
                    updateUnlockButtonText(btnUnlock);
                });
            });
        }

        if (btnUnlock != null) {
            updateUnlockButtonText(btnUnlock);
            btnUnlock.setOnClickListener(v -> {
                haptics.click();
                BiometricUnlockHelper.authenticateAndUnlock(requireActivity(), new BiometricUnlockHelper.UnlockListener() {
                    @Override
                    public void onUnlockStarted() {
                        haptics.heavy();
                    }

                    @Override
                    public void onUnlockCompleted() {
                        haptics.click();
                    }

                    @Override
                    public void onUnlockFailed(String reason) {}
                });
            });
        }
    }

    private void updateUnlockButtonText(Button btnUnlock) {
        if (btnUnlock == null || getContext() == null) return;
        boolean configured = BiometricUnlockHelper.isPinConfigured(getContext());
        if (configured) {
            btnUnlock.setText("👆 Scan Fingerprint to Unlock Laptop");
        } else {
            btnUnlock.setText("🔑 Setup PIN & Unlock Laptop");
        }
    }

    private void dispatchKeyboard(KeyboardEventPacket packet) {
        if (ws.isConnected()) ws.sendKeyboardEvent(packet);
        if (bt.isConnected()) bt.sendKeyboardEvent(packet);
    }

    private void bindKeyTap(View root, int viewId, String key) {
        Button btn = root.findViewById(viewId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                haptics.click();
                dispatchKeyboard(KeyboardEventPacket.keyTap(key));
            });
        }
    }

    private void bindDirectShortcut(View root, int viewId, String[] keys) {
        Button btn = root.findViewById(viewId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                haptics.click();
                dispatchKeyboard(KeyboardEventPacket.shortcut(keys));
            });
        }
    }

    // =========================================================
    // MODE 2: AUTO-TYPER & BLUETOOTH CONNECTION ENGINE
    // =========================================================

    private void initAutoTyperViews(View root) {
        btnHelpHeader = root.findViewById(R.id.btn_help_header);
        btnDebugHeader = root.findViewById(R.id.btn_debug_header);

        dotConnectionStatus = root.findViewById(R.id.dot_connection_status);
        badgeBtStatus = root.findViewById(R.id.badge_bt_status);
        badgeHidStatus = root.findViewById(R.id.badge_hid_status);
        tvConnectedDeviceName = root.findViewById(R.id.tv_connected_device_name);
        btnDisconnectBt = root.findViewById(R.id.btn_disconnect_bt);
        switchKeepAlive = root.findViewById(R.id.switch_keep_alive);
        switchAutoReconnect = root.findViewById(R.id.switch_auto_reconnect);

        btnPasteClipboard = root.findViewById(R.id.btn_paste_clipboard);
        etCodeEditor = root.findViewById(R.id.et_code_editor);
        tvTotalCharacters = root.findViewById(R.id.tv_total_characters);
        tvTotalWords = root.findViewById(R.id.tv_total_words);

        tvSpeedReadout = root.findViewById(R.id.tv_speed_readout);
        seekbarTypingSpeed = root.findViewById(R.id.seekbar_typing_speed);
        btnPreset5Cps = root.findViewById(R.id.btn_preset_5_cps);
        btnPreset10Cps = root.findViewById(R.id.btn_preset_10_cps);
        btnPreset20Cps = root.findViewById(R.id.btn_preset_20_cps);
        switchHumanVariation = root.findViewById(R.id.switch_human_variation);

        badgeTypingStatus = root.findViewById(R.id.badge_typing_status);
        tvProgressCharacters = root.findViewById(R.id.tv_progress_characters);
        tvProgressPercent = root.findViewById(R.id.tv_progress_percent);
        pbTypingProgress = root.findViewById(R.id.pb_typing_progress);
        tvActualSpeed = root.findViewById(R.id.tv_actual_speed);
        tvRemainingTime = root.findViewById(R.id.tv_remaining_time);
        btnActionStartPause = root.findViewById(R.id.btn_action_start_pause);
        btnActionStop = root.findViewById(R.id.btn_action_stop);
        btnEmergencyStop = root.findViewById(R.id.btn_emergency_stop);

        if (btnHelpHeader != null) btnHelpHeader.setOnClickListener(v -> showHelpDialog());
        View iconBtHelp = root.findViewById(R.id.icon_bt_help);
        if (iconBtHelp != null) iconBtHelp.setOnClickListener(v -> showHelpDialog());
        if (btnDebugHeader != null) btnDebugHeader.setOnClickListener(v -> showDebugMenu());
    }

    private void setupConnectionCard() {
        if (switchKeepAlive != null) {
            switchKeepAlive.setChecked(bt.isKeepAliveEnabled());
            switchKeepAlive.setOnCheckedChangeListener((buttonView, isChecked) -> {
                haptics.click();
                bt.setKeepConnectionAlive(isChecked);
            });
        }

        if (switchAutoReconnect != null) {
            switchAutoReconnect.setChecked(bt.isAutoReconnectEnabled());
            switchAutoReconnect.setOnCheckedChangeListener((buttonView, isChecked) -> {
                haptics.click();
                bt.setAutoReconnect(isChecked);
            });
        }

        if (btnDisconnectBt != null) {
            btnDisconnectBt.setOnClickListener(v -> {
                haptics.click();
                if (bt.isConnected()) {
                    bt.disconnect();
                    updateConnectionUi();
                } else {
                    new ConnectDialog(requireContext()).show();
                }
            });
        }
    }

    private void updateConnectionUi() {
        if (!isAdded() || dotConnectionStatus == null) return;
        boolean connected = bt.isConnected();
        boolean btEnabled = bt.isBluetoothEnabled();
        boolean hidReg = bt.isHidRegistered();

        int statusColor = connected ? ContextCompat.getColor(requireContext(), R.color.status_connected)
                : ContextCompat.getColor(requireContext(), R.color.status_disconnected);
        dotConnectionStatus.setBackgroundTintList(ColorStateList.valueOf(statusColor));

        if (badgeBtStatus != null) {
            if (btEnabled) {
                badgeBtStatus.setText("BT: ON");
                badgeBtStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_green_bg)));
                badgeBtStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_green_text));
            } else {
                badgeBtStatus.setText("BT: OFF");
                badgeBtStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_gray_bg)));
                badgeBtStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_gray_text));
            }
        }

        if (badgeHidStatus != null) {
            if (hidReg) {
                badgeHidStatus.setText("HID: Registered");
                badgeHidStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_green_bg)));
                badgeHidStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_green_text));
            } else {
                badgeHidStatus.setText("HID: Ready");
                badgeHidStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_gray_bg)));
                badgeHidStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_gray_text));
            }
        }

        if (tvConnectedDeviceName != null) {
            if (connected) {
                String devName = bt.getConnectedDeviceName();
                tvConnectedDeviceName.setText(devName != null ? devName : "Connected Host");
                btnDisconnectBt.setText("Disconnect");
                btnDisconnectBt.setTextColor(ContextCompat.getColor(requireContext(), R.color.btn_danger));
            } else {
                tvConnectedDeviceName.setText("Not Connected");
                btnDisconnectBt.setText("Connect");
                btnDisconnectBt.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_blue_light));
            }
        }
    }

    private void setupTextEditor() {
        if (btnPasteClipboard != null) {
            btnPasteClipboard.setOnClickListener(v -> {
                haptics.click();
                ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null) {
                    ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
                    CharSequence text = item.coerceToText(requireContext());
                    if (text != null && text.length() > 0) {
                        etCodeEditor.setText(text);
                        etCodeEditor.setSelection(text.length());
                        Toast.makeText(requireContext(), "Pasted " + numFormat.format(text.length()) + " characters", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(requireContext(), "Clipboard is empty", Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (etCodeEditor != null) {
            etCodeEditor.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateTextCounts(s != null ? s.toString() : "");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        updateTextCounts("");
    }

    private void updateTextCounts(String text) {
        if (tvTotalCharacters == null || tvTotalWords == null) return;
        int length = text.length();
        int words = 0;
        String trimmed = text.trim();
        if (!trimmed.isEmpty()) {
            words = trimmed.split("\\s+").length;
        }

        tvTotalCharacters.setText("Total characters: " + numFormat.format(length));
        tvTotalWords.setText("Words: " + numFormat.format(words));

        if (currentState == TyperState.IDLE && tvProgressCharacters != null) {
            tvProgressCharacters.setText("0 / " + numFormat.format(length) + " characters");
        }
    }

    private void setupSpeedControls() {
        currentSpeedCps = 65;
        if (seekbarTypingSpeed != null) {
            seekbarTypingSpeed.setProgress(currentSpeedCps);
            seekbarTypingSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    currentSpeedCps = Math.max(1, progress);
                    if (tvSpeedReadout != null) tvSpeedReadout.setText(currentSpeedCps + " chars/sec");
                    bt.setTypingCps(currentSpeedCps);
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    haptics.click();
                }
            });
        }

        if (tvSpeedReadout != null) tvSpeedReadout.setText(currentSpeedCps + " chars/sec");

        if (btnPreset5Cps != null) btnPreset5Cps.setOnClickListener(v -> setCps(5));
        if (btnPreset10Cps != null) btnPreset10Cps.setOnClickListener(v -> setCps(10));
        if (btnPreset20Cps != null) btnPreset20Cps.setOnClickListener(v -> setCps(20));

        if (switchHumanVariation != null) {
            switchHumanVariation.setOnCheckedChangeListener((buttonView, isChecked) -> {
                haptics.click();
                bt.setHumanVariation(isChecked);
            });
        }
    }

    private void setCps(int cps) {
        haptics.click();
        currentSpeedCps = cps;
        if (seekbarTypingSpeed != null) seekbarTypingSpeed.setProgress(cps);
        if (tvSpeedReadout != null) tvSpeedReadout.setText(cps + " chars/sec");
        bt.setTypingCps(cps);
    }

    private void setupTyperControls() {
        if (btnActionStartPause != null) {
            btnActionStartPause.setOnClickListener(v -> {
                haptics.heavy();
                if (currentState == TyperState.IDLE || currentState == TyperState.COMPLETED) {
                    startTyping();
                } else if (currentState == TyperState.TYPING) {
                    bt.pauseTypingStream();
                } else if (currentState == TyperState.PAUSED) {
                    bt.resumeTypingStream();
                }
            });
        }

        if (btnActionStop != null) {
            btnActionStop.setOnClickListener(v -> {
                haptics.click();
                bt.stopTypingStream();
            });
        }

        if (btnEmergencyStop != null) {
            btnEmergencyStop.setOnClickListener(v -> {
                haptics.heavy();
                bt.emergencyStopAll();
                Toast.makeText(requireContext(), "EMERGENCY STOP: All keys released", Toast.LENGTH_SHORT).show();
                setTyperState(TyperState.IDLE);
            });
        }
    }

    private void startTyping() {
        if (etCodeEditor == null) return;
        String text = etCodeEditor.getText().toString();
        if (text.isEmpty()) {
            Toast.makeText(requireContext(), "Enter or paste some text to type!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!bt.isConnected() && !ws.isConnected()) {
            Toast.makeText(requireContext(), "Not connected! Connect via Bluetooth or Wi-Fi to type.", Toast.LENGTH_LONG).show();
        }

        boolean humanVariation = switchHumanVariation != null && switchHumanVariation.isChecked();
        bt.startTypingStream(text, currentSpeedCps, humanVariation, new BluetoothController.TypingCallback() {
            @Override
            public void onProgress(int current, int total, double cps, long remainingMs) {
                if (!isAdded()) return;
                if (tvProgressCharacters != null) {
                    tvProgressCharacters.setText(numFormat.format(current) + " / " + numFormat.format(total) + " characters");
                }
                double percent = total > 0 ? (current * 100.0 / total) : 0.0;
                if (tvProgressPercent != null) {
                    tvProgressPercent.setText(String.format(Locale.US, "%.1f%%", percent));
                }
                if (pbTypingProgress != null) {
                    pbTypingProgress.setProgress((int) (percent * 10));
                }
                if (tvActualSpeed != null) {
                    tvActualSpeed.setText(String.format(Locale.US, "Speed: %.1f CPS", cps));
                }
                if (tvRemainingTime != null) {
                    tvRemainingTime.setText("Remaining: " + formatDuration(remainingMs));
                }
            }

            @Override
            public void onStatusChanged(String status) {
                if (!isAdded()) return;
                switch (status) {
                    case "TYPING":
                        setTyperState(TyperState.TYPING);
                        break;
                    case "PAUSED":
                        setTyperState(TyperState.PAUSED);
                        break;
                    case "COMPLETED":
                        setTyperState(TyperState.COMPLETED);
                        break;
                    default:
                        setTyperState(TyperState.IDLE);
                        break;
                }
            }

            @Override
            public void onCompleted() {
                if (!isAdded()) return;
                haptics.click();
                Toast.makeText(requireContext(), "Typing completed successfully!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onStopped() {
                if (!isAdded()) return;
                setTyperState(TyperState.IDLE);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                setTyperState(TyperState.IDLE);
            }
        });
    }

    private void setTyperState(TyperState state) {
        this.currentState = state;
        if (!isAdded() || badgeTypingStatus == null) return;

        switch (state) {
            case TYPING:
                badgeTypingStatus.setText("TYPING");
                badgeTypingStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_blue_bg)));
                badgeTypingStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_blue_text));

                btnActionStartPause.setText("❚❚ PAUSE");
                btnActionStartPause.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.btn_pause_amber)));
                btnActionStartPause.setTextColor(ContextCompat.getColor(requireContext(), R.color.bg_primary));

                btnActionStop.setEnabled(true);
                btnActionStop.setAlpha(1.0f);
                break;

            case PAUSED:
                badgeTypingStatus.setText("PAUSED");
                badgeTypingStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_amber_bg)));
                badgeTypingStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_amber_text));

                btnActionStartPause.setText("▶ RESUME");
                btnActionStartPause.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_blue)));
                btnActionStartPause.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

                btnActionStop.setEnabled(true);
                btnActionStop.setAlpha(1.0f);
                break;

            case COMPLETED:
                badgeTypingStatus.setText("DONE");
                badgeTypingStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_green_bg)));
                badgeTypingStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_green_text));

                btnActionStartPause.setText("▶ START TYPING");
                btnActionStartPause.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_blue)));
                btnActionStartPause.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

                btnActionStop.setEnabled(false);
                btnActionStop.setAlpha(0.5f);
                break;

            case IDLE:
            default:
                badgeTypingStatus.setText("IDLE");
                badgeTypingStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.badge_gray_bg)));
                badgeTypingStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.badge_gray_text));

                btnActionStartPause.setText("▶ START TYPING");
                btnActionStartPause.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_blue)));
                btnActionStartPause.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

                btnActionStop.setEnabled(false);
                btnActionStop.setAlpha(0.5f);
                break;
        }
    }

    private String formatDuration(long ms) {
        if (ms <= 0) return "0s";
        long totalSeconds = ms / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        long hours = minutes / 60;

        if (hours > 0) {
            return String.format(Locale.US, "%dh %dm", hours, minutes % 60);
        } else if (minutes > 0) {
            return String.format(Locale.US, "%dm %02ds", minutes, seconds);
        } else {
            return seconds + "s";
        }
    }

    private void showHelpDialog() {
        haptics.click();
        new AlertDialog.Builder(requireContext())
                .setTitle("Bluetooth Keyboard & Typer")
                .setMessage("• Live Keyboard Tab:\nType keystrokes in real-time or tap modifiers and shortcuts like Alt+Tab, Win+L, Ctrl+C, etc.\n\n• Auto-Typer Tab:\nPaste code or long text to stream character-by-character to your computer over Bluetooth HID or Wi-Fi.\n\n• Speed & Variation:\nSelect 5, 10, 20 CPS or use the slider up to 100 CPS. Toggle 'Random human-like variation' for organic typing speed.\n\n• Keep Connection Alive:\nUses WakeLock and subtle heartbeats to prevent Android from dropping connection.\n\n• Emergency Stop:\nImmediately halts streaming and releases all keyboard modifier keys.")
                .setPositiveButton("Got It", null)
                .show();
    }

    private void showDebugMenu() {
        haptics.click();
        new AlertDialog.Builder(requireContext())
                .setTitle("Debug & Quick Tools")
                .setItems(new CharSequence[]{
                        "Release All Keys (Emergency)",
                        "Test Key Press (Space)",
                        "Test Key Press (Enter)",
                        "Re-register HID App"
                }, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            bt.emergencyStopAll();
                            Toast.makeText(requireContext(), "Keys released", Toast.LENGTH_SHORT).show();
                            break;
                        case 1:
                            dispatchKeyboard(KeyboardEventPacket.keyTap("space"));
                            break;
                        case 2:
                            dispatchKeyboard(KeyboardEventPacket.keyTap("enter"));
                            break;
                        case 3:
                            bt.reRegisterHidApp();
                            updateConnectionUi();
                            Toast.makeText(requireContext(), "HID app re-registered", Toast.LENGTH_SHORT).show();
                            break;
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // BluetoothListener Callbacks
    @Override
    public void onBluetoothConnected(String deviceName, boolean isHid) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(this::updateConnectionUi);
        }
    }

    @Override
    public void onBluetoothDisconnected() {
        if (getActivity() != null) {
            getActivity().runOnUiThread(this::updateConnectionUi);
        }
    }

    @Override
    public void onBluetoothStateChanged(String state) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(this::updateConnectionUi);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (bt != null) {
            bt.removeListener(this);
        }
    }
}
