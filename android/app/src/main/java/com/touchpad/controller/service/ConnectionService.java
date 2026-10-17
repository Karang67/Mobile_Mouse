package com.touchpad.controller.service;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.touchpad.controller.MainActivity;
import com.touchpad.controller.R;
import com.touchpad.controller.network.BluetoothController;
import com.touchpad.controller.network.WebSocketManager;

public class ConnectionService extends Service {
    private static final String TAG = "ConnectionService";
    private static final String CHANNEL_ID = "touchpad_connection_channel";
    private static final int NOTIFICATION_ID = 1001;

    public static final String ACTION_START = "com.touchpad.controller.action.START";
    public static final String ACTION_STOP = "com.touchpad.controller.action.STOP";
    public static final String ACTION_DISCONNECT = "com.touchpad.controller.action.DISCONNECT";
    public static final String EXTRA_DEVICE_NAME = "extra_device_name";

    private PowerManager.WakeLock wakeLock;
    private static boolean isRunning = false;

    public static boolean isServiceRunning() {
        return isRunning;
    }

    public static void start(Context context, String deviceName) {
        Intent intent = new Intent(context, ConnectionService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_DEVICE_NAME, deviceName);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, ConnectionService.class);
        intent.setAction(ACTION_STOP);
        context.startService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        acquireWakeLock();
        isRunning = true;
        Log.d(TAG, "ConnectionService created and WakeLock acquired");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_DISCONNECT.equals(action)) {
                Log.d(TAG, "Disconnect requested from notification");
                BluetoothController.getInstance(getApplicationContext()).disconnect();
                WebSocketManager.getInstance().disconnect();
                stopSelf();
                return START_NOT_STICKY;
            } else if (ACTION_STOP.equals(action)) {
                stopSelf();
                return START_NOT_STICKY;
            }

            String deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME);
            if (deviceName == null || deviceName.isEmpty()) {
                deviceName = "Connected Device";
            }
            startForegroundNotification(deviceName);
        }
        return START_STICKY;
    }

    @SuppressLint("ForegroundServiceType")
    private void startForegroundNotification(String deviceName) {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pOpenApp = PendingIntent.getActivity(
                this, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent disconnectIntent = new Intent(this, ConnectionService.class);
        disconnectIntent.setAction(ACTION_DISCONNECT);
        PendingIntent pDisconnect = PendingIntent.getService(
                this, 1, disconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("🟢 Touchpad Active")
                .setContentText("Connected to " + deviceName + " • Background active")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setContentIntent(pOpenApp)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", pDisconnect)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Touchpad Active Connection",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps Bluetooth & Wi-Fi connection active when switching apps");
            channel.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    @SuppressLint("WakelockTimeout")
    private void acquireWakeLock() {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MobileTouchpad:ConnectionWakeLock");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {}
            wakeLock = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        releaseWakeLock();
        stopForeground(true);
        Log.d(TAG, "ConnectionService destroyed and WakeLock released");
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
