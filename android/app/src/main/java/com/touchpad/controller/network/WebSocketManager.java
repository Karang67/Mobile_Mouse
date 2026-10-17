package com.touchpad.controller.network;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.touchpad.controller.model.AuthPacket;
import com.touchpad.controller.model.KeyboardEventPacket;
import com.touchpad.controller.model.MediaEventPacket;
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.model.PresentationEventPacket;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class WebSocketManager {
    private static final String TAG = "WebSocketManager";
    private static WebSocketManager instance;

    public interface ConnectionListener {
        void onConnected(String serverName);
        void onDisconnected(String reason);
        void onConnecting();
        void onLatencyUpdated(int latencyMs);
        void onError(String error);
    }

    private final OkHttpClient client;
    private final Gson gson = new Gson();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private WebSocket webSocket;
    private ConnectionListener listener;
    private String currentIp;
    private int currentPort = 8765;
    private String currentPin = "";
    private volatile boolean isConnected = false;
    private volatile boolean isConnecting = false;

    // Debug stats
    public final AtomicLong totalMoves = new AtomicLong(0);
    public final AtomicLong totalClicks = new AtomicLong(0);
    public final AtomicLong totalScrolls = new AtomicLong(0);
    public volatile String lastEventStr = "NONE";
    public volatile int currentLatencyMs = 0;

    private long lastPingTime = 0;
    private final Handler pingHandler = new Handler(Looper.getMainLooper());
    private final Runnable pingRunnable;

    private WebSocketManager() {
        client = new OkHttpClient.Builder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(10, TimeUnit.SECONDS)
                .build();

        pingRunnable = new Runnable() {
            @Override
            public void run() {
                if (isConnected && webSocket != null) {
                    lastPingTime = System.currentTimeMillis();
                    JsonObject pingObj = new JsonObject();
                    pingObj.addProperty("type", "ping");
                    pingObj.addProperty("timestamp", lastPingTime);
                    sendDirect(gson.toJson(pingObj));
                }
                pingHandler.postDelayed(this, 3000);
            }
        };
    }

    public static synchronized WebSocketManager getInstance() {
        if (instance == null) {
            instance = new WebSocketManager();
        }
        return instance;
    }

    public void setConnectionListener(ConnectionListener listener) {
        this.listener = listener;
    }

    public boolean isConnected() {
        return isConnected;
    }

    public boolean isConnecting() {
        return isConnecting;
    }

    public synchronized void connect(String ip, int port, String pin) {
        if (isConnected && ip != null && ip.equals(currentIp) && port == currentPort) {
            return; // Already connected to this server
        }

        disconnect();
        this.currentIp = ip;
        this.currentPort = port;
        this.currentPin = pin != null ? pin : "";
        this.isConnecting = true;

        if (listener != null) {
            mainHandler.post(() -> listener.onConnecting());
        }

        String wsUrl = "ws://" + ip + ":" + port;
        Log.d(TAG, "Connecting to " + wsUrl);

        Request request = new Request.Builder().url(wsUrl).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket ws, Response response) {
                Log.d(TAG, "WebSocket opened, sending auth packet...");
                AuthPacket auth = new AuthPacket(android.os.Build.MODEL, currentPin);
                ws.send(gson.toJson(auth));
            }

            @Override
            public void onMessage(WebSocket ws, String text) {
                try {
                    JsonObject msg = gson.fromJson(text, JsonObject.class);
                    String type = msg.has("type") ? msg.get("type").getAsString() : "";

                    if ("auth_response".equals(type) || "connected".equals(type)) {
                        boolean success = !msg.has("success") || msg.get("success").getAsBoolean();
                        if (success) {
                            isConnected = true;
                            isConnecting = false;
                            String serverName = msg.has("serverName") ? msg.get("serverName").getAsString() : "Desktop PC";
                            mainHandler.post(() -> {
                                if (listener != null) listener.onConnected(serverName);
                            });
                            pingHandler.removeCallbacks(pingRunnable);
                            pingHandler.post(pingRunnable);
                        } else {
                            String err = msg.has("message") ? msg.get("message").getAsString() : "Authentication failed";
                            mainHandler.post(() -> {
                                if (listener != null) listener.onError(err);
                            });
                            disconnect();
                        }
                    } else if ("pong".equals(type)) {
                        long now = System.currentTimeMillis();
                        int latency = (int) (now - lastPingTime);
                        currentLatencyMs = Math.max(1, latency);
                        mainHandler.post(() -> {
                            if (listener != null) listener.onLatencyUpdated(currentLatencyMs);
                        });
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing incoming message: " + text, e);
                }
            }

            @Override
            public void onClosing(WebSocket ws, int code, String reason) {
                ws.close(1000, null);
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                handleDisconnect(reason);
            }

            @Override
            public void onFailure(WebSocket ws, Throwable t, Response response) {
                Log.e(TAG, "WebSocket failure: " + t.getMessage());
                handleDisconnect(t.getMessage());
            }
        });
    }

    private synchronized void handleDisconnect(String reason) {
        isConnected = false;
        isConnecting = false;
        pingHandler.removeCallbacks(pingRunnable);
        mainHandler.post(() -> {
            if (listener != null) listener.onDisconnected(reason != null ? reason : "Disconnected");
        });
    }

    public synchronized void disconnect() {
        pingHandler.removeCallbacks(pingRunnable);
        if (webSocket != null) {
            try {
                webSocket.close(1000, "User disconnected");
            } catch (Exception ignored) {}
            webSocket = null;
        }
        isConnected = false;
        isConnecting = false;
    }

    private void sendDirect(String json) {
        WebSocket ws = this.webSocket;
        if (ws != null && isConnected) {
            ws.send(json);
        }
    }

    public void sendMouseMove(int dx, int dy) {
        WebSocket ws = this.webSocket;
        if (isConnected && ws != null) {
            totalMoves.incrementAndGet();
            lastEventStr = "MOVE dx=" + dx + " dy=" + dy;
            JsonObject obj = new JsonObject();
            obj.addProperty("type", "move");
            obj.addProperty("dx", dx);
            obj.addProperty("dy", dy);
            ws.send(gson.toJson(obj));
        }
    }

    public void sendMouseEvent(MouseEventPacket packet) {
        WebSocket ws = this.webSocket;
        if (isConnected && ws != null) {
            String type = packet.getType();
            if ("move".equals(type)) {
                totalMoves.incrementAndGet();
                lastEventStr = "MOVE dx=" + packet.getDx() + " dy=" + packet.getDy();
            } else if ("scroll".equals(type)) {
                totalScrolls.incrementAndGet();
                lastEventStr = "SCROLL dy=" + packet.getDy();
            } else {
                totalClicks.incrementAndGet();
                lastEventStr = "CLICK " + packet.getButton();
            }
            ws.send(gson.toJson(packet));
        }
    }

    public void sendKeyboardEvent(KeyboardEventPacket packet) {
        WebSocket ws = this.webSocket;
        if (isConnected && ws != null) {
            ws.send(gson.toJson(packet));
        }
    }

    public void sendMediaEvent(MediaEventPacket packet) {
        WebSocket ws = this.webSocket;
        if (isConnected && ws != null) {
            ws.send(gson.toJson(packet));
        }
    }

    public void sendPresentationEvent(PresentationEventPacket packet) {
        WebSocket ws = this.webSocket;
        if (isConnected && ws != null) {
            ws.send(gson.toJson(packet));
        }
    }

    public void unlockLaptop(String pin, Runnable onDone) {
        if (!isConnected) return;
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                // 1. Wake screen / dismiss lock screen
                sendKeyboardEvent(KeyboardEventPacket.keyTap("space"));
                Thread.sleep(500);

                // 2. Type PIN or Password
                if (pin != null && !pin.isEmpty()) {
                    sendKeyboardEvent(KeyboardEventPacket.typeText(pin));
                }

                Thread.sleep(200);
                // 3. Press Enter
                sendKeyboardEvent(KeyboardEventPacket.keyTap("enter"));

                if (onDone != null) {
                    mainHandler.post(onDone);
                }
            } catch (Exception e) {
                Log.e(TAG, "unlockLaptop error: " + e.getMessage());
            }
        });
    }
}
