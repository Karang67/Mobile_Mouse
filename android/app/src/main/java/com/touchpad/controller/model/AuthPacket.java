package com.touchpad.controller.model;

import com.google.gson.annotations.SerializedName;

public class AuthPacket {
    @SerializedName("type")
    private String type = "auth";

    @SerializedName("clientName")
    private String clientName;

    @SerializedName("pin")
    private String pin;

    @SerializedName("version")
    private String version = "1.0.0";

    public AuthPacket(String clientName, String pin) {
        this.clientName = clientName;
        this.pin = pin;
    }

    public String getType() { return type; }
    public String getClientName() { return clientName; }
    public String getPin() { return pin; }
}
