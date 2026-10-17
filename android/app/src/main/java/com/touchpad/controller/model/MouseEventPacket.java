package com.touchpad.controller.model;

import com.google.gson.annotations.SerializedName;

public class MouseEventPacket {
    @SerializedName("type")
    private String type;

    @SerializedName("dx")
    private Integer dx;

    @SerializedName("dy")
    private Integer dy;

    @SerializedName("button")
    private String button;

    public MouseEventPacket(String type) {
        this.type = type;
    }

    public static MouseEventPacket move(int dx, int dy) {
        MouseEventPacket p = new MouseEventPacket("move");
        p.dx = dx;
        p.dy = dy;
        return p;
    }

    public static MouseEventPacket click(String button) {
        MouseEventPacket p = new MouseEventPacket("click");
        p.button = button;
        return p;
    }

    public static MouseEventPacket doubleClick() {
        return new MouseEventPacket("doubleClick");
    }

    public static MouseEventPacket buttonDown(String button) {
        MouseEventPacket p = new MouseEventPacket("buttonDown");
        p.button = button;
        return p;
    }

    public static MouseEventPacket buttonUp(String button) {
        MouseEventPacket p = new MouseEventPacket("buttonUp");
        p.button = button;
        return p;
    }

    public static MouseEventPacket scroll(int dx, int dy) {
        MouseEventPacket p = new MouseEventPacket("scroll");
        p.dx = dx;
        p.dy = dy;
        return p;
    }

    public String getType() { return type; }
    public Integer getDx() { return dx; }
    public Integer getDy() { return dy; }
    public String getButton() { return button; }
}
