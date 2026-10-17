package com.touchpad.controller.model;

public class ServerDevice {
    private String name;
    private String ip;
    private int port;
    private int latencyMs;

    public ServerDevice(String name, String ip, int port) {
        this.name = name;
        this.ip = ip;
        this.port = port;
        this.latencyMs = -1;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public int getLatencyMs() { return latencyMs; }
    public void setLatencyMs(int latencyMs) { this.latencyMs = latencyMs; }

    public String getAddress() {
        return ip + ":" + port;
    }
}
