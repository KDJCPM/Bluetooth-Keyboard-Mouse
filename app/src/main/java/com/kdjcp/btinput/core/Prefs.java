package com.kdjcp.btinput.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Small typed wrapper around SharedPreferences. */
public final class Prefs {

    public static final String SIDE_TOP = "top";
    public static final String SIDE_BOTTOM = "bottom";
    public static final String SIDE_LEFT = "left";
    public static final String SIDE_RIGHT = "right";

    private static final String FILE = "bt_keyboard_mouse";
    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean showKeyboard() {
        return sp.getBoolean("show_keyboard", true);
    }

    public void setShowKeyboard(boolean value) {
        sp.edit().putBoolean("show_keyboard", value).apply();
    }

    public boolean showTouchpad() {
        return sp.getBoolean("show_touchpad", true);
    }

    public void setShowTouchpad(boolean value) {
        sp.edit().putBoolean("show_touchpad", value).apply();
    }

    public String touchpadSide() {
        String value = sp.getString("touchpad_side", SIDE_TOP);
        if (!SIDE_TOP.equals(value) && !SIDE_BOTTOM.equals(value)
                && !SIDE_LEFT.equals(value) && !SIDE_RIGHT.equals(value)) {
            return SIDE_TOP;
        }
        return value;
    }

    public void setTouchpadSide(String side) {
        sp.edit().putString("touchpad_side", side).apply();
    }

    public float keyboardScale() {
        return clamp(sp.getFloat("keyboard_scale", 1.0f), 0.6f, 1.4f);
    }

    public void setKeyboardScale(float value) {
        sp.edit().putFloat("keyboard_scale", clamp(value, 0.6f, 1.4f)).apply();
    }

    public float touchpadScale() {
        return clamp(sp.getFloat("touchpad_scale", 1.0f), 0.6f, 1.4f);
    }

    public void setTouchpadScale(float value) {
        sp.edit().putFloat("touchpad_scale", clamp(value, 0.6f, 1.4f)).apply();
    }

    public float sensitivity() {
        return clamp(sp.getFloat("touchpad_sensitivity", 1.0f), 0.4f, 2.5f);
    }

    public void setSensitivity(float value) {
        sp.edit().putFloat("touchpad_sensitivity", clamp(value, 0.4f, 2.5f)).apply();
    }

    public boolean floatingKeyboard() {
        return sp.getBoolean("floating_keyboard", false);
    }

    public void setFloatingKeyboard(boolean value) {
        sp.edit().putBoolean("floating_keyboard", value).apply();
    }

    public boolean sawFloatingHint() {
        return sp.getBoolean("saw_floating_hint", false);
    }

    public void markFloatingHintSeen() {
        sp.edit().putBoolean("saw_floating_hint", true).apply();
    }

    public List<FloatingControl> floatingControls() {
        String raw = sp.getString("floating_controls", "");
        if (raw == null || raw.trim().isEmpty()) {
            return FloatingControl.defaults();
        }
        try {
            JSONArray array = new JSONArray(raw);
            List<FloatingControl> result = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                FloatingControl c = FloatingControl.fromJson(
                        array.optJSONObject(i));
                if (c != null) {
                    result.add(c);
                }
            }
            if (result.isEmpty()) {
                return FloatingControl.defaults();
            }
            return result;
        } catch (JSONException e) {
            return FloatingControl.defaults();
        }
    }

    public void saveFloatingControls(List<FloatingControl> controls) {
        JSONArray array = new JSONArray();
        for (FloatingControl c : controls) {
            try {
                array.put(c.toJson());
            } catch (JSONException ignored) {
                // A single malformed control cannot break the whole layout.
            }
        }
        sp.edit().putString("floating_controls", array.toString()).apply();
    }

    public void resetFloatingControls() {
        sp.edit().remove("floating_controls").apply();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
