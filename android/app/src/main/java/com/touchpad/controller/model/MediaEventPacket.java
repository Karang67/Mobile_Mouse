package com.touchpad.controller.model;

import com.google.gson.annotations.SerializedName;

public class MediaEventPacket {
    @SerializedName("type")
    private String type = "media";

    @SerializedName("action")
    private String action;

    public MediaEventPacket(String action) {
        this.action = action;
    }

    public static MediaEventPacket create(String action) {
        return new MediaEventPacket(action);
    }

    public String getType() { return type; }
    public String getAction() { return action; }
}
