package com.touchpad.controller.model;

import com.google.gson.annotations.SerializedName;

public class KeyboardEventPacket {
    @SerializedName("type")
    private String type;

    @SerializedName("key")
    private String key;

    @SerializedName("text")
    private String text;

    @SerializedName("keys")
    private String[] keys;

    public KeyboardEventPacket(String type) {
        this.type = type;
    }

    public static KeyboardEventPacket keyTap(String key) {
        KeyboardEventPacket p = new KeyboardEventPacket("keyTap");
        p.key = key;
        return p;
    }

    public static KeyboardEventPacket keyDown(String key) {
        KeyboardEventPacket p = new KeyboardEventPacket("keyDown");
        p.key = key;
        return p;
    }

    public static KeyboardEventPacket keyUp(String key) {
        KeyboardEventPacket p = new KeyboardEventPacket("keyUp");
        p.key = key;
        return p;
    }

    public static KeyboardEventPacket typeText(String text) {
        KeyboardEventPacket p = new KeyboardEventPacket("typeText");
        p.text = text;
        return p;
    }

    public static KeyboardEventPacket shortcut(String[] keys) {
        KeyboardEventPacket p = new KeyboardEventPacket("shortcut");
        p.keys = keys;
        return p;
    }

    public String getType() { return type; }
    public String getKey() { return key; }
    public String getText() { return text; }
    public String[] getKeys() { return keys; }
}
