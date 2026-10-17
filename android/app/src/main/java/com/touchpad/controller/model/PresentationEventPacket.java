package com.touchpad.controller.model;

import com.google.gson.annotations.SerializedName;

public class PresentationEventPacket {
    @SerializedName("type")
    private String type = "presentation";

    @SerializedName("action")
    private String action;

    public PresentationEventPacket(String action) {
        this.action = action;
    }

    public static PresentationEventPacket create(String action) {
        return new PresentationEventPacket(action);
    }

    public String getType() { return type; }
    public String getAction() { return action; }
}
