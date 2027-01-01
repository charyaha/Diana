package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.view.InputDevice;
import android.view.KeyEvent;

import com.limelight.ui.Keys;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The player's own buttons for what is done during a game. Each kind of gamepad remembers its own.
 * A button games never use works at a press; one they use is held for a second; several are pressed
 * together, then let go.
 */
public final class Shortcuts {
    public static final String LEAVE = "leave", MENU = "menu", DISCONNECT = "disconnect", QUIT = "quit";
    /** Only the menu has its own buttons now: everything else is inside it. */
    public static final String[] ACTIONS = {LEAVE};
    public static final String CONSOLE = "console", XBOX = "xbox", PLAYSTATION = "ps", SWITCH = "switch",
            OTHER = "other";
    public static final long HOLD = 1000;

    /** Which memory the buttons of this gamepad belong to. */
    public static String padType(InputDevice device) {
        // Keys that come from no gamepad at all are the console's own buttons
        if (device == null
                || !com.limelight.binding.input.BuiltinGamepad.isGamepad(device)
                || com.limelight.binding.input.BuiltinGamepad.isHandheld(device)) {
            return CONSOLE;
        }
        switch (device.getVendorId()) {
            case 0x054c:
                return PLAYSTATION;
            case 0x045e:
                return XBOX;
            case 0x057e:
                return SWITCH;
            default:
                return OTHER;
        }
    }

    private static String pref(String type, String action) {
        return "shortcut_" + type + "_" + action;
    }

    /** The buttons chosen for an action on this kind of gamepad, empty when none. */
    public static Set<Integer> get(Context context, String type, String action) {
        Set<Integer> keys = new TreeSet<>();
        String saved = PreferenceManager.getDefaultSharedPreferences(context).getString(pref(type, action), "");
        for (String code : saved.split(",")) {
            if (code.matches("\\d+")) {
                keys.add(Integer.parseInt(code));
            }
        }
        return keys;
    }

    /** Saves the choice; the same buttons are taken away from any other action of this gamepad. */
    public static void set(Context context, String type, String action, Set<Integer> keys) {
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        StringBuilder saved = new StringBuilder();
        for (int code : new TreeSet<>(keys)) {
            saved.append(code).append(',');
        }
        if (!keys.isEmpty()) {
            for (String other : ACTIONS) {
                if (!other.equals(action) && get(context, type, other).equals(keys)) {
                    editor.remove(pref(type, other));
                }
            }
        }
        editor.putString(pref(type, action), saved.toString()).apply();
    }

    /** The name of a button, as drawn on this kind of gamepad. */
    public static String name(Context context, int code) {
        String style = Keys.current(context);
        boolean sony = "ps".equals(style);
        boolean nintendo = "switch".equals(style);
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A:
                return sony ? "\u2715" : nintendo ? "B" : "A";
            case KeyEvent.KEYCODE_BUTTON_B:
                return sony ? "\u25CB" : nintendo ? "A" : "B";
            case KeyEvent.KEYCODE_BUTTON_X:
                return sony ? "\u25A1" : nintendo ? "Y" : "X";
            case KeyEvent.KEYCODE_BUTTON_Y:
                return sony ? "\u25B3" : nintendo ? "X" : "Y";
            case KeyEvent.KEYCODE_BUTTON_L1:
                return nintendo ? "L" : sony ? "L1" : "LB";
            case KeyEvent.KEYCODE_BUTTON_R1:
                return nintendo ? "R" : sony ? "R1" : "RB";
            case KeyEvent.KEYCODE_BUTTON_L2:
                return nintendo ? "ZL" : sony ? "L2" : "LT";
            case KeyEvent.KEYCODE_BUTTON_R2:
                return nintendo ? "ZR" : sony ? "R2" : "RT";
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
                return sony || nintendo ? "L3" : "LS";
            case KeyEvent.KEYCODE_BUTTON_THUMBR:
                return sony || nintendo ? "R3" : "RS";
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                return nintendo ? "\u2212" : sony ? "Create" : "Select";
            case KeyEvent.KEYCODE_BUTTON_START:
                return nintendo ? "+" : sony ? "Options" : "Start";
            case KeyEvent.KEYCODE_BUTTON_MODE:
                return sony ? "PS" : "Home";
            case KeyEvent.KEYCODE_BACK:
                return context.getString(com.limelight.R.string.keys_back);
            case KeyEvent.KEYCODE_DPAD_UP:
                return "\u2191";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "\u2193";
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return "\u2190";
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return "\u2192";
            default:
                return KeyEvent.keyCodeToString(code).replace("KEYCODE_", "").replace("BUTTON_", "");
        }
    }

    public static String names(Context context, Set<Integer> keys) {
        List<String> names = new ArrayList<>();
        for (int code : keys) {
            names.add(name(context, code));
        }
        return String.join(" + ", names);
    }

    /** A button games never use: given to an action, it is not passed on to the PC. */
    static boolean spare(int code) {
        return code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_MODE
                || code >= KeyEvent.KEYCODE_BUTTON_1 && code <= KeyEvent.KEYCODE_BUTTON_16;
    }

    /** Follows the buttons held during a game. */
    public static final class Watch {
        public interface Done {
            void run(String action, int deviceId);
        }

        private final Context context;
        private final Done done;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Set<Integer> held = new TreeSet<>();
        private String armed;
        private Runnable waiting;
        private boolean ownLeave;

        public Watch(Context context, Done done) {
            this.context = context;
            this.done = done;
        }

        /** True when the player chose other buttons than the usual four to leave. */
        public boolean ownLeave() {
            return ownLeave;
        }

        /** True when the button must not reach the PC. */
        public boolean down(KeyEvent event) {
            String type = padType(event.getDevice());
            int code = event.getKeyCode();
            ownLeave = !get(context, type, LEAVE).isEmpty();
            if (event.getRepeatCount() > 0) {
                return swallowed(type, code);
            }
            held.add(code);
            cancelHold();
            armed = null;
            int deviceId = event.getDeviceId();
            for (String action : ACTIONS) {
                Set<Integer> keys = get(context, type, action);
                if (!keys.equals(held)) {
                    continue;
                }
                if (keys.size() > 1) {
                    armed = action;
                } else {
                    waiting = () -> {
                        waiting = null;
                        done.run(action, deviceId);
                    };
                    // Nothing to tell apart from play: no reason to make the player wait
                    handler.postDelayed(waiting, spare(code) ? 0 : HOLD);
                }
            }
            return swallowed(type, code);
        }

        public boolean up(KeyEvent event) {
            int code = event.getKeyCode();
            held.remove(code);
            // A press let go before it was run still counts
            if (waiting != null && spare(code)) {
                Runnable now = waiting;
                cancelHold();
                now.run();
            }
            cancelHold();
            if (held.isEmpty() && armed != null) {
                String action = armed;
                armed = null;
                done.run(action, event.getDeviceId());
            }
            return swallowed(padType(event.getDevice()), code);
        }

        /** After another window had the buttons: their release was never seen. */
        public void forget() {
            held.clear();
            armed = null;
            cancelHold();
        }

        private void cancelHold() {
            if (waiting != null) {
                handler.removeCallbacks(waiting);
                waiting = null;
            }
        }

        private boolean swallowed(String type, int code) {
            if (!spare(code)) {
                return false;
            }
            for (String action : ACTIONS) {
                if (get(context, type, action).equals(Collections.singleton(code))) {
                    return true;
                }
            }
            return false;
        }
    }

    private Shortcuts() {}
}
