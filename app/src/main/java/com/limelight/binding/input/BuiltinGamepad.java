package com.limelight.binding.input;

import android.content.Context;
import android.view.InputDevice;
import android.view.MotionEvent;

import androidx.preference.PreferenceManager;

import com.limelight.profiles.ProfilesManager;

/** The handheld's own controls step aside as soon as another gamepad is connected. */
public final class BuiltinGamepad {
    public static final String PREF = "builtin_gamepad";
    public static final String AUTO = "auto";
    public static final String OFF = "off";

    private static final String PADS_ON = "app_pads_on2";
    private static final String PADS_OFF = "app_pads_off2";

    /** Ticked or unticked by hand in the gamepad list, it then wins over the automatic rule. */
    private static volatile java.util.Set<String> forcedOn = new java.util.HashSet<>();
    private static volatile java.util.Set<String> forcedOff = new java.util.HashSet<>();

    public static void load(Context context) {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        forcedOn = new java.util.HashSet<>(prefs.getStringSet(PADS_ON, new java.util.HashSet<>()));
        forcedOff = new java.util.HashSet<>(prefs.getStringSet(PADS_OFF, new java.util.HashSet<>()));
    }

    public static void choose(Context context, InputDevice dev, boolean used) {
        load(context);
        java.util.Set<String> on = new java.util.HashSet<>(forcedOn);
        java.util.Set<String> off = new java.util.HashSet<>(forcedOff);
        on.remove(key(dev));
        off.remove(key(dev));
        (used ? on : off).add(key(dev));
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putStringSet(PADS_ON, on).putStringSet(PADS_OFF, off).apply();
        load(context);
    }

    private static final String PLAYER = "app_pad_player2_";

    /** Player number chosen for this gamepad (1 to 4), 0 for automatic. */
    public static int player(Context context, InputDevice dev) {
        return PreferenceManager.getDefaultSharedPreferences(context).getInt(PLAYER + key(dev), 0);
    }

    public static void setPlayer(Context context, InputDevice dev, int player) {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        android.content.SharedPreferences.Editor edit = prefs.edit();
        // One gamepad per number: whoever had it goes back to automatic
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (player != 0 && entry.getKey().startsWith(PLAYER) && Integer.valueOf(player).equals(entry.getValue())) {
                edit.remove(entry.getKey());
            }
        }
        if (player == 0) {
            edit.remove(PLAYER + key(dev));
        } else {
            edit.putInt(PLAYER + key(dev), player);
        }
        edit.apply();
    }

    /** Back to the automatic rule for every gamepad. */
    public static void reset(Context context) {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        android.content.SharedPreferences.Editor edit = prefs.edit().remove(PADS_ON).remove(PADS_OFF);
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(PLAYER)) {
                edit.remove(key);
            }
        }
        edit.apply();
        load(context);
    }

    public static java.util.List<InputDevice> connected() {
        java.util.List<InputDevice> pads = new java.util.ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice dev = InputDevice.getDevice(id);
            if (dev != null && !dev.isVirtual() && isGamepad(dev)
                    && (dev.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {
                pads.add(dev);
            }
        }
        return pads;
    }

    /** The gamepads to list: the console's copy is left out when the real Sony pad is there. */
    public static java.util.List<InputDevice> shown() {
        java.util.List<InputDevice> pads = connected();
        if (hasExternalGamepad()) {
            pads.removeIf(BuiltinGamepad::isHandheld);
        }
        if (sonyConnected()) {
            pads.removeIf(dev -> dev.getVendorId() == 0x2020 && dev.getProductId() == 0x111);
        }
        return pads;
    }

    public static String label(InputDevice dev) {
        // The full name the system gives, the built-in controls being marked as such
        return isHandheld(dev) ? "Console (" + dev.getName() + ")" : dev.getName();
    }

    public static String setting(Context context) {
        load(context);
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getString(PREF, AUTO);
    }

    public static String key(InputDevice dev) {
        return dev.getVendorId() + ":" + dev.getProductId() + ":" + dev.getName();
    }

    public static boolean isGamepad(InputDevice dev) {
        return (dev.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
                dev.getMotionRange(MotionEvent.AXIS_X) != null &&
                dev.getMotionRange(MotionEvent.AXIS_Y) != null;
    }

    private static boolean isBuiltin(InputDevice dev, String setting) {
        return key(dev).equals(setting);
    }

    /** Device id of the gamepad that started the game, -1 when unknown (touch, Beacon). */
    public static volatile int lead = -1;

    /** AYN (Odin) built-in controls. 0x2020:0x111 "DualSense Edge" is the player's Bluetooth pad. */
    public static boolean isHandheld(InputDevice dev) {
        return dev.getVendorId() == 0x2020 && dev.getProductId() == 0x112;
    }

    private static boolean sonyConnected() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice other = InputDevice.getDevice(id);
            if (other != null && other.getVendorId() == 0x054c && isGamepad(other)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasExternalGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice other = InputDevice.getDevice(id);
            if (other != null && !other.isVirtual() && !isHandheld(other) && isGamepad(other)
                    && (other.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    && !shouldIgnore(other, AUTO)) {
                return true;
            }
        }
        return false;
    }

    /** The built-in controls when another gamepad is there, or a pad picked by hand. */
    public static boolean shouldIgnore(InputDevice dev, String setting) {
        if (dev == null || OFF.equals(setting) || !isGamepad(dev)) {
            return false;
        }
        // The built-in controls play alone, and only alone: never without controls, never beside
        if (isHandheld(dev)) {
            return hasExternalGamepad();
        }
        if (forcedOff.contains(key(dev))) {
            return true;
        }
        if (forcedOn.contains(key(dev))) {
            return false;
        }
        // As in the first betas: with the real Sony pad there, the console's copy of it stays silent
        if (dev.getVendorId() == 0x2020 && dev.getProductId() == 0x111 && sonyConnected()) {
            return true;
        }
        if (AUTO.equals(setting) || !isBuiltin(dev, setting)) {
            return false;
        }
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice other = InputDevice.getDevice(id);
            if (other != null && isGamepad(other) && !isBuiltin(other, setting)) {
                return true;
            }
        }
        return false;
    }

    /** Player number and name of each pad, in the order they will be declared to the PC. */
    public static java.util.List<String[]> players(Context context, boolean multi) {
        load(context);
        String setting = setting(context);
        java.util.List<InputDevice> pads = shown();
        pads.removeIf(dev -> shouldIgnore(dev, setting));
        pads.sort((a, b) -> Boolean.compare(b.getId() == lead, a.getId() == lead));
        String[] names = new String[4];
        for (InputDevice dev : pads) {
            int chosen = player(context, dev) - 1;
            if (chosen >= 0 && chosen < 4 && names[chosen] == null) {
                names[chosen] = shortName(dev);
            }
        }
        for (InputDevice dev : pads) {
            int chosen = player(context, dev) - 1;
            if (chosen >= 0 && chosen < 4 && shortName(dev).equals(names[chosen])) {
                continue;
            }
            for (int i = 0; i < 4; i++) {
                if (names[i] == null) {
                    names[i] = shortName(dev);
                    break;
                }
            }
        }
        java.util.List<String[]> players = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if (names[i] != null) {
                players.add(new String[]{String.valueOf(multi ? i + 1 : 1), names[i]});
            }
        }
        return players;
    }

    private static String shortName(InputDevice dev) {
        return isHandheld(dev) ? "Console" : dev.getName().replace(" Wireless Controller", "");
    }

    private BuiltinGamepad() {}
}
