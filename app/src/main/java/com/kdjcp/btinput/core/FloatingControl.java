package com.kdjcp.btinput.core;

import org.json.JSONArray;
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

    public static final int MOUSE_ACTION_NONE = 0;
    public static final int MOUSE_ACTION_LEFT = 1;
    public static final int MOUSE_ACTION_RIGHT = 2;
    public static final int MOUSE_ACTION_MIDDLE = 3;
    public static final int MOUSE_ACTION_SCROLL_UP = 4;
    public static final int MOUSE_ACTION_SCROLL_DOWN = 5;

    public String id = UUID.randomUUID().toString();
    public String type = TYPE_SETTINGS;
    public String label = "设置";
    public int usage;
    /** Multi-key binding. When empty, {@link #usage} is the binding. */
    public final List<Integer> combo = new ArrayList<>();
    /** Optional mouse action bound to this key control. */
    public int mouseAction = MOUSE_ACTION_NONE;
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

    public boolean isKeyControl() {
        return TYPE_KEY.equals(type);
    }

    public List<Integer> binding() {
        if (!combo.isEmpty()) {
            return combo;
        }
        if (usage > 0) {
            List<Integer> single = new ArrayList<>();
            single.add(usage);
            return single;
        }
        return new ArrayList<>();
    }

    public boolean hasBinding() {
        return !binding().isEmpty() || mouseAction != MOUSE_ACTION_NONE;
    }

    public void setBinding(List<Integer> usages) {
        List<Integer> copy = usages == null
                ? new ArrayList<>() : new ArrayList<>(usages);
        combo.clear();
        for (Integer value : copy) {
            if (value != null && value > 0 && !combo.contains(value)) {
                combo.add(value);
            }
        }
        usage = combo.isEmpty() ? 0 : combo.get(0);
    }

    public String bindingLabel() {
        List<Integer> keys = binding();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (builder.length() > 0) {
                builder.append(" + ");
            }
            builder.append(HidKeys.labelForUsage(keys.get(i)));
        }
        if (mouseAction != MOUSE_ACTION_NONE) {
            if (builder.length() > 0) {
                builder.append(" + ");
            }
            builder.append(HidKeys.mouseActionLabel(mouseAction));
        }
        return builder.length() == 0 ? "未绑定" : builder.toString();
    }

    public String keyboardBindingLabel() {
        List<Integer> keys = binding();
        if (keys.isEmpty()) {
            return "未绑定";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) {
                builder.append(" + ");
            }
            builder.append(HidKeys.labelForUsage(keys.get(i)));
        }
        return builder.toString();
    }

    public static FloatingControl blank(float x, float y) {
        FloatingControl control = new FloatingControl(TYPE_KEY, "新控件",
                76, 44, x, y);
        control.usage = 0;
        return control;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type);
        o.put("label", label);
        o.put("usage", usage);
        o.put("mouse", mouseAction);
        JSONArray keys = new JSONArray();
        for (Integer key : binding()) {
            keys.put(key);
        }
        o.put("combo", keys);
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
        c.mouseAction = o.optInt("mouse", MOUSE_ACTION_NONE);
        JSONArray keys = o.optJSONArray("combo");
        if (keys != null) {
            for (int i = 0; i < keys.length(); i++) {
                int value = keys.optInt(i, 0);
                if (value > 0 && !c.combo.contains(value)) {
                    c.combo.add(value);
                }
            }
        }
        c.x = (float) o.optDouble("x", 0.5);
        c.y = (float) o.optDouble("y", 0.5);
        c.widthDp = Math.max(36, o.optInt("w", 72));
        c.heightDp = Math.max(32, o.optInt("h", 44));
        c.x = Math.max(0f, Math.min(1f, c.x));
        c.y = Math.max(0f, Math.min(1f, c.y));
        // Older profiles used dedicated left/right/middle/scroll control
        // types.  They are ordinary, editable key controls now.
        if (TYPE_LEFT.equals(c.type)
                || TYPE_RIGHT.equals(c.type)
                || TYPE_MIDDLE.equals(c.type)
                || TYPE_SCROLL_UP.equals(c.type)
                || TYPE_SCROLL_DOWN.equals(c.type)) {
            if (TYPE_LEFT.equals(c.type)) c.mouseAction = MOUSE_ACTION_LEFT;
            else if (TYPE_RIGHT.equals(c.type)) c.mouseAction = MOUSE_ACTION_RIGHT;
            else if (TYPE_MIDDLE.equals(c.type)) c.mouseAction = MOUSE_ACTION_MIDDLE;
            else if (TYPE_SCROLL_UP.equals(c.type)) c.mouseAction = MOUSE_ACTION_SCROLL_UP;
            else c.mouseAction = MOUSE_ACTION_SCROLL_DOWN;
            c.type = TYPE_KEY;
            c.usage = 0;
        }
        return c;
    }

    public static List<FloatingControl> defaults() {
        List<FloatingControl> list = new ArrayList<>();
        list.add(new FloatingControl(TYPE_SETTINGS, "⚙ 设置", 84, 44, 0.02f, 0.12f));
        list.add(new FloatingControl(TYPE_KEYBOARD, "⌨ 键盘", 76, 44, 0.78f, 0.12f));
        FloatingControl left = new FloatingControl(TYPE_KEY, "左键",
                46, 38, 0.90f, 0.27f);
        left.mouseAction = MOUSE_ACTION_LEFT;
        FloatingControl right = new FloatingControl(TYPE_KEY, "右键",
                46, 38, 0.90f, 0.37f);
        right.mouseAction = MOUSE_ACTION_RIGHT;
        list.add(left);
        list.add(right);
        return list;
    }
}
