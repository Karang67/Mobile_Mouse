package com.touchpad.controller.network;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.touchpad.controller.model.ServerDevice;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NetworkDiscovery {
    private static final String TAG = "NetworkDiscovery";
    private static final int DEFAULT_PORT = 8765;

    public interface DiscoveryCallback {
        void onServerFound(ServerDevice server);
        void onScanFinished(List<ServerDevice> servers);
    }

    public static void discoverServers(Context context, DiscoveryCallback callback) {
        ExecutorService executor = Executors.newFixedThreadPool(20);
        Handler mainHandler = new Handler(Looper.getMainLooper());
        List<ServerDevice> foundList = new ArrayList<>();

        executor.execute(() -> {
            try {
                // 1. Listen for UDP broadcast announcements
                DatagramSocket socket = new DatagramSocket();
                socket.setBroadcast(true);
                socket.setSoTimeout(1500);

                String pingMsg = "DISCOVER_TOUCHPAD_SERVER";
                byte[] sendData = pingMsg.getBytes();

                InetAddress broadcastAddr = getBroadcastAddress(context);
                if (broadcastAddr != null) {
                    DatagramPacket sendPacket = new DatagramPacket(sendData, sendData.length, broadcastAddr, DEFAULT_PORT);
                    socket.send(sendPacket);
                }

                // Listen for responses
                byte[] recvBuf = new byte[1024];
                DatagramPacket recvPacket = new DatagramPacket(recvBuf, recvBuf.length);
                long deadline = System.currentTimeMillis() + 1500;
                while (System.currentTimeMillis() < deadline) {
                    try {
                        socket.receive(recvPacket);
                        String msg = new String(recvPacket.getData(), 0, recvPacket.getLength());
                        String ip = recvPacket.getAddress().getHostAddress();
                        JSONObject json = new JSONObject(msg);
                        String name = json.optString("name", "Desktop Server");
                        int port = json.optInt("port", DEFAULT_PORT);

                        ServerDevice server = new ServerDevice(name, ip, port);
                        if (!containsIp(foundList, ip)) {
                            foundList.add(server);
                            mainHandler.post(() -> callback.onServerFound(server));
                        }
                    } catch (Exception ignored) {
                        break;
                    }
                }
                socket.close();
            } catch (Exception e) {
                Log.e(TAG, "UDP discovery error: " + e.getMessage());
            }

            // 2. Subnet quick HTTP probe for active servers
            String baseIp = getSubnetBaseIp(context);
            if (baseIp != null) {
                for (int i = 1; i <= 254; i++) {
                    final String targetIp = baseIp + "." + i;
                    executor.execute(() -> {
                        try {
                            URL url = new URL("http://" + targetIp + ":" + DEFAULT_PORT + "/api/info");
                            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                            conn.setConnectTimeout(600);
                            conn.setReadTimeout(600);
                            conn.setRequestMethod("GET");

                            if (conn.getResponseCode() == 200) {
                                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                                StringBuilder sb = new StringBuilder();
                                String line;
                                while ((line = reader.readLine()) != null) sb.append(line);
                                reader.close();

                                JSONObject json = new JSONObject(sb.toString());
                                String name = json.optString("computerName", "Desktop PC");
                                int port = json.optInt("port", DEFAULT_PORT);

                                ServerDevice server = new ServerDevice(name, targetIp, port);
                                synchronized (foundList) {
                                    if (!containsIp(foundList, targetIp)) {
                                        foundList.add(server);
                                        mainHandler.post(() -> callback.onServerFound(server));
                                    }
                                }
                            }
                            conn.disconnect();
                        } catch (Exception ignored) {}
                    });
                }
            }

            try {
                Thread.sleep(1800);
            } catch (InterruptedException ignored) {}

            mainHandler.post(() -> callback.onScanFinished(foundList));
            executor.shutdown();
        });
    }

    private static boolean containsIp(List<ServerDevice> list, String ip) {
        for (ServerDevice s : list) {
            if (s.getIp().equals(ip)) return true;
        }
        return false;
    }

    private static InetAddress getBroadcastAddress(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return null;
            DhcpInfo dhcp = wifi.getDhcpInfo();
            if (dhcp == null) return null;

            int broadcast = (dhcp.ipAddress & dhcp.netmask) | ~dhcp.netmask;
            byte[] quads = new byte[4];
            for (int k = 0; k < 4; k++) {
                quads[k] = (byte) ((broadcast >> k * 8) & 0xFF);
            }
            return InetAddress.getByAddress(quads);
        } catch (Exception e) {
            return null;
        }
    }

    private static String getSubnetBaseIp(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return null;
            DhcpInfo dhcp = wifi.getDhcpInfo();
            if (dhcp == null || dhcp.ipAddress == 0) return null;

            int ip = dhcp.ipAddress;
            return (ip & 0xFF) + "." + ((ip >> 8) & 0xFF) + "." + ((ip >> 16) & 0xFF);
        } catch (Exception e) {
            return null;
        }
    }
}
