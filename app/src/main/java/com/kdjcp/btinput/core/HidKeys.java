package com.kdjcp.btinput.core;

/** HID keyboard usage IDs used by the on-screen keyboard and floating keys. */
public final class HidKeys {

    public static final int MOD_LEFT_CTRL = 0xE0;
    public static final int MOD_LEFT_SHIFT = 0xE1;
    public static final int MOD_LEFT_ALT = 0xE2;
    public static final int MOD_LEFT_GUI = 0xE3;

    public static final int ESC = 0x29;
    public static final int ENTER = 0x28;
    public static final int TAB = 0x2B;
    public static final int SPACE = 0x2C;
    public static final int BACKSPACE = 0x2A;
    public static final int CAPS_LOCK = 0x39;
    public static final int DELETE = 0x4C;
    public static final int HOME = 0x4A;
    public static final int END = 0x4D;
    public static final int PAGE_UP = 0x4B;
    public static final int PAGE_DOWN = 0x4E;
    public static final int RIGHT = 0x4F;
    public static final int LEFT = 0x50;
    public static final int DOWN = 0x51;
    public static final int UP = 0x52;

    public static final int MOUSE_LEFT = 1;
    public static final int MOUSE_RIGHT = 2;
    public static final int MOUSE_MIDDLE = 4;

    private HidKeys() {
    }

    public static boolean isModifier(int usage) {
        return usage >= 0xE0 && usage <= 0xE7;
    }

    public static int modifierBit(int usage) {
        return 1 << (usage - 0xE0);
    }

    /**
     * Maps a printable character to its US-layout HID usage ID.  The second
     * array element (when returned via {@link #charInfo(char)}) says whether
     * the host needs Shift held for that character.
     */
    public static int usageForChar(char c) {
        int[] info = charInfo(c);
        return info == null ? 0 : info[0];
    }

    public static boolean shiftForChar(char c) {
        int[] info = charInfo(c);
        return info != null && info[1] == 1;
    }

    public static int[] charInfo(char c) {
        if (c >= 'a' && c <= 'z') {
            return new int[]{0x04 + (c - 'a'), 0};
        }
        if (c >= 'A' && c <= 'Z') {
            return new int[]{0x04 + (c - 'A'), 1};
        }
        if (c >= '1' && c <= '9') {
            return new int[]{0x1E + (c - '1'), 0};
        }
        switch (c) {
            case '0': return new int[]{0x27, 0};
            case '\n': return new int[]{ENTER, 0};
            case '\t': return new int[]{TAB, 0};
            case ' ': return new int[]{SPACE, 0};
            case '-': return new int[]{0x2D, 0};
            case '_': return new int[]{0x2D, 1};
            case '=': return new int[]{0x2E, 0};
            case '+': return new int[]{0x2E, 1};
            case '[': return new int[]{0x2F, 0};
            case '{': return new int[]{0x2F, 1};
            case ']': return new int[]{0x30, 0};
            case '}': return new int[]{0x30, 1};
            case '\\': return new int[]{0x31, 0};
            case '|': return new int[]{0x31, 1};
            case ';': return new int[]{0x33, 0};
            case ':': return new int[]{0x33, 1};
            case '\'': return new int[]{0x34, 0};
            case '"': return new int[]{0x34, 1};
            case '`': return new int[]{0x35, 0};
            case '~': return new int[]{0x35, 1};
            case ',': return new int[]{0x36, 0};
            case '<': return new int[]{0x36, 1};
            case '.': return new int[]{0x37, 0};
            case '>': return new int[]{0x37, 1};
            case '/': return new int[]{0x38, 0};
            case '?': return new int[]{0x38, 1};
            case '!': return new int[]{0x1E, 1};
            case '@': return new int[]{0x1F, 1};
            case '#': return new int[]{0x20, 1};
            case '$': return new int[]{0x21, 1};
            case '%': return new int[]{0x22, 1};
            case '^': return new int[]{0x23, 1};
            case '&': return new int[]{0x24, 1};
            case '*': return new int[]{0x25, 1};
            case '(': return new int[]{0x26, 1};
            case ')': return new int[]{0x27, 1};
            default: return null;
        }
    }

    public static String labelForUsage(int usage) {
        if (usage <= 0) {
            return "未绑定";
        }
        if (usage >= 0x04 && usage <= 0x1D) {
            return String.valueOf((char) ('A' + usage - 0x04));
        }
        if (usage >= 0x1E && usage <= 0x27) {
            return usage == 0x27 ? "0"
                    : String.valueOf((char) ('1' + usage - 0x1E));
        }
        switch (usage) {
            case ENTER: return "Enter";
            case ESC: return "Esc";
            case TAB: return "Tab";
            case SPACE: return "空格";
            case BACKSPACE: return "退格";
            case CAPS_LOCK: return "Caps";
            case DELETE: return "Del";
            case HOME: return "Home";
            case END: return "End";
            case PAGE_UP: return "PgUp";
            case PAGE_DOWN: return "PgDn";
            case LEFT: return "←";
            case RIGHT: return "→";
            case UP: return "↑";
            case DOWN: return "↓";
            case MOD_LEFT_CTRL: return "Ctrl";
            case MOD_LEFT_ALT: return "Alt";
            case MOD_LEFT_SHIFT: return "Shift";
            case MOD_LEFT_GUI: return "Win";
            case 0x2D: return "-";
            case 0x2E: return "=";
            case 0x2F: return "[";
            case 0x30: return "]";
            case 0x31: return "\\";
            case 0x33: return ";";
            case 0x34: return "'";
            case 0x35: return "`";
            case 0x36: return ",";
            case 0x37: return ".";
            case 0x38: return "/";
            case 0xE4: return "右Ctrl";
            case 0xE5: return "右Shift";
            case 0xE6: return "右Alt";
            case 0xE7: return "右Win";
            default:
                if (usage >= 0x3A && usage <= 0x45) {
                    return "F" + (usage - 0x39);
                }
                return "键";
        }
    }

    public static String mouseActionLabel(int action) {
        switch (action) {
            case FloatingControl.MOUSE_ACTION_LEFT: return "左键";
            case FloatingControl.MOUSE_ACTION_RIGHT: return "右键";
            case FloatingControl.MOUSE_ACTION_MIDDLE: return "中键";
            case FloatingControl.MOUSE_ACTION_SCROLL_UP: return "滚↑";
            case FloatingControl.MOUSE_ACTION_SCROLL_DOWN: return "滚↓";
            default: return "";
        }
    }

    public static int mouseActionMask(int action) {
        switch (action) {
            case FloatingControl.MOUSE_ACTION_LEFT: return MOUSE_LEFT;
            case FloatingControl.MOUSE_ACTION_RIGHT: return MOUSE_RIGHT;
            case FloatingControl.MOUSE_ACTION_MIDDLE: return MOUSE_MIDDLE;
            default: return 0;
        }
    }

    public static boolean isMouseScrollAction(int action) {
        return action == FloatingControl.MOUSE_ACTION_SCROLL_UP
                || action == FloatingControl.MOUSE_ACTION_SCROLL_DOWN;
    }

    public static String comboLabel(String separator, int... usages) {
        if (usages == null || usages.length == 0) {
            return "未绑定";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < usages.length; i++) {
            if (i > 0) {
                builder.append(separator);
            }
            builder.append(labelForUsage(usages[i]));
        }
        return builder.toString();
    }
}
