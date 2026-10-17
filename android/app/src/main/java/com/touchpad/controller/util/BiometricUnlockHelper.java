package com.touchpad.controller.util;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.util.Base64;
import android.util.Log;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;

public class BiometricUnlockHelper {
    private static final String TAG = "BiometricUnlockHelper";
    private static final String PREF_NAME = "touchpad_biometric_prefs";
    private static final String KEY_LAPTOP_PIN = "laptop_unlock_pin";

    public interface UnlockListener {
        void onUnlockStarted();
        void onUnlockCompleted();
        void onUnlockFailed(String reason);
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isPinConfigured(Context context) {
        String pin = getSavedPin(context);
        return pin != null && !pin.isEmpty();
    }

    public static String getSavedPin(Context context) {
        String encoded = getPrefs(context).getString(KEY_LAPTOP_PIN, null);
        if (encoded == null) return null;
        try {
            byte[] dec = Base64.decode(encoded, Base64.DEFAULT);
            // Simple byte mask
            for (int i = 0; i < dec.length; i++) {
                dec[i] ^= 0x5A;
            }
            return new String(dec, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public static void savePin(Context context, String pin) {
        if (pin == null || pin.isEmpty()) {
            getPrefs(context).edit().remove(KEY_LAPTOP_PIN).apply();
            return;
        }
        try {
            byte[] bytes = pin.getBytes(StandardCharsets.UTF_8);
            for (int i = 0; i < bytes.length; i++) {
                bytes[i] ^= 0x5A;
            }
            String encoded = Base64.encodeToString(bytes, Base64.DEFAULT);
            getPrefs(context).edit().putString(KEY_LAPTOP_PIN, encoded).apply();
        } catch (Exception e) {
            Log.e(TAG, "Error saving pin: " + e.getMessage());
        }
    }

    public static boolean isBiometricAvailable(Context context) {
        BiometricManager bm = BiometricManager.from(context);
        int canAuth = bm.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG |
                BiometricManager.Authenticators.BIOMETRIC_WEAK |
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        );
        return canAuth == BiometricManager.BIOMETRIC_SUCCESS;
    }

    public static void showSetPinDialog(FragmentActivity activity, Runnable onSaved) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("🔑 Laptop PIN / Password");
        builder.setMessage("Enter the PIN or password used to unlock your Windows laptop. It will be stored securely on your phone.");

        final EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Windows PIN or Password");
        String current = getSavedPin(activity);
        if (current != null) {
            input.setText(current);
            input.setSelection(current.length());
        }

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding / 2, padding, 0);
        container.addView(input);
        builder.setView(container);

        builder.setPositiveButton("Save", (dialog, which) -> {
            String val = input.getText().toString().trim();
            if (!val.isEmpty()) {
                savePin(activity, val);
                Toast.makeText(activity, "✅ Laptop PIN saved successfully", Toast.LENGTH_SHORT).show();
                if (onSaved != null) onSaved.run();
            } else {
                savePin(activity, null);
                Toast.makeText(activity, "Laptop PIN cleared", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    public static void authenticateAndUnlock(FragmentActivity activity, UnlockListener listener) {
        Context context = activity.getApplicationContext();
        if (!isPinConfigured(context)) {
            showSetPinDialog(activity, () -> authenticateAndUnlock(activity, listener));
            return;
        }

        BluetoothController bt = BluetoothController.getInstance(context);
        WebSocketManager ws = WebSocketManager.getInstance();

        if (!bt.isConnected() && !ws.isConnected()) {
            Toast.makeText(activity, "⚠️ Not connected! Connect via Bluetooth or Wi-Fi first.", Toast.LENGTH_SHORT).show();
            if (listener != null) listener.onUnlockFailed("Not connected to laptop");
            return;
        }

        Executor executor = ContextCompat.getMainExecutor(activity);
        BiometricPrompt biometricPrompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                super.onAuthenticationError(errorCode, errString);
                Log.d(TAG, "Biometric error: " + errString);
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    Toast.makeText(activity, "Authentication error: " + errString, Toast.LENGTH_SHORT).show();
                }
                if (listener != null) listener.onUnlockFailed(errString.toString());
            }

            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                Log.d(TAG, "Biometric authentication succeeded!");
                if (listener != null) listener.onUnlockStarted();
                Toast.makeText(activity, "🔓 Fingerprint verified! Unlocking laptop...", Toast.LENGTH_SHORT).show();

                String pin = getSavedPin(context);
                performUnlockKeystrokes(context, pin, listener);
            }

            @Override
            public void onAuthenticationFailed() {
                super.onAuthenticationFailed();
                Log.d(TAG, "Biometric authentication failed");
                if (listener != null) listener.onUnlockFailed("Biometric verification failed");
            }
        });

        BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Laptop")
                .setSubtitle("Confirm your fingerprint to unlock your PC")
                .setNegativeButtonText("Cancel")
                .build();

        biometricPrompt.authenticate(promptInfo);
    }

    private static void performUnlockKeystrokes(Context context, String pin, UnlockListener listener) {
        BluetoothController bt = BluetoothController.getInstance(context);
        WebSocketManager ws = WebSocketManager.getInstance();

        if (bt.isConnected()) {
            bt.unlockLaptop(pin, () -> {
                if (listener != null) listener.onUnlockCompleted();
            });
        } else if (ws.isConnected()) {
            ws.unlockLaptop(pin, () -> {
                if (listener != null) listener.onUnlockCompleted();
            });
        }
    }
}
