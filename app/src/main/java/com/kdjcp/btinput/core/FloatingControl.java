package com.kdjcp.btinput.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Serializable model for one freely positioned floating control. */
public final class FloatingControl {

    public static final String TYPE_SETTINGS = "settings";
    public static final String TYPE_KEYBOARD = "keyboard";
    public static final String TYPE_LEFT = "left";
    public static final String TYPE_RIGHT = "right";
    public static final String TYPE_MIDDLE = "middle";
    public static final String TYPE_SCROLL_UP = "scroll_up";
    public static final String TYPE_SCROLL_DOWN = "scroll_down";
    public static final String TYPE_KEY = "key";

    public String id = UUID.randomUUID().toString();
    public String type = TYPE_SETTINGS;
    public String label = "设置";
    public int usage;
    /** Normalized top-left position inside the movable area, 0..1. */
    public float x = 0.5f;
    public float y = 0.5f;
    public int widthDp = 72;
    public int heightDp = 44;

    public FloatingControl() {
    }

    public FloatingControl(String type, String label, int widthDp, int heightDp,
                           float x, float y) {
        this.type = type;
        this.label = label;
        this.widthDp = widthDp;
        this.heightDp = heightDp;
        this.x = x;
        this.y = y;
    }

    public boolean isSettings() {
        return TYPE_SETTINGS.equals(type);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type);
        o.put("label", label);
        o.put("usage", usage);
        o.put("x", x);
        o.put("y", y);
        o.put("w", widthDp);
        o.put("h", heightDp);
        return o;
    }

    public static FloatingControl fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        FloatingControl c = new FloatingControl();
        c.id = o.optString("id", UUID.randomUUID().toString());
        c.type = o.optString("type", TYPE_KEY);
        c.label = o.optString("label", "键");
        c.usage = o.optInt("usage", 0);
        c.x = (float) o.optDouble("x", 0.5);
        c.y = (float) o.optDouble("y", 0.5);
        c.widthDp = Math.max(36, o.optInt("w", 72));
        c.heightDp = Math.max(32, o.optInt("h", 44));
        c.x = Math.max(0f, Math.min(1f, c.x));
        c.y = Math.max(0f, Math.min(1f, c.y));
        return c;
    }

    public static List<FloatingControl> defaults() {
        List<FloatingControl> list = new ArrayList<>();
        list.add(new FloatingControl(TYPE_SETTINGS, "⚙ 设置", 84, 44, 0.02f, 0.12f));
        list.add(new FloatingControl(TYPE_KEYBOARD, "⌨ 键盘", 76, 44, 0.78f, 0.12f));
        list.add(new FloatingControl(TYPE_LEFT, "左键", 46, 38, 0.90f, 0.27f));
        list.add(new FloatingControl(TYPE_RIGHT, "右键", 46, 38, 0.90f, 0.37f));
        return list;
    }
}
