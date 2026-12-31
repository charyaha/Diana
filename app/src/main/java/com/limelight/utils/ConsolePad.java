package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;

import com.limelight.binding.input.BuiltinGamepad;

import java.nio.charset.Charset;

/**
 * AYN handhelds (Odin): switches the built-in controls to "Disconnect" while a game is streamed
 * with another gamepad, so that the system shows the real pad instead of its own copy of it.
 * Uses the maker's service, the same way as the OdinTools application.
 */
public final class ConsolePad {
    private static final String[] KEYS = {
            "temp_abxy_layout_mode", "no_create_gamepad_button_layout", "flip_button_layout"};
    private static final String[] DISCONNECT = {"2", "1", "0"};
    /** The controls always come back in Xbox mode, the player's choice. */
    private static final String[] XBOX = {"0", "0", "1"};
    private static final String SAVED = "console_pad_saved";
    private static final String ENABLED = "console_pad_cut";
    /** A stop against switching back and forth forever if the real pad never shows. */
    private static int cuts;
    private static long lastCut;
    private static final String SLEEP_MINUTES = "pads_sleep_minutes";

    static IBinder service() {
        try {
            return (IBinder) Class.forName("android.os.ServiceManager")
                    .getDeclaredMethod("getService", String.class)
                    .invoke(null, "PServerBinder");
        } catch (Throwable e) {
            return null;
        }
    }

    public static boolean available() {
        return service() != null;
    }

    public static boolean enabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(ENABLED, enabled).apply();
    }

    static String run(IBinder service, String command) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeStringArray(new String[]{command, "1"});
            service.transact(0, data, reply, 0);
            byte[] answer = reply.createByteArray();
            return answer == null ? "" : new String(answer, Charset.defaultCharset()).trim();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /** Bluetooth off then on: the pads lose their link and switch themselves off. */
    public static void switchPadsOff() {
        IBinder service = service();
        if (service == null) {
            return;
        }
        new Thread(() -> {
            try {
                if (!run(service, "settings get global bluetooth_on").equals("1")) {
                    return;
                }
                run(service, "svc bluetooth disable");
                Thread.sleep(3000);
                run(service, "svc bluetooth enable");
                Journal.add("Veille : Bluetooth coupé puis rallumé");
            } catch (Exception e) {
                Journal.add("Veille : extinction des manettes impossible, " + e);
            }
        }).start();
    }

    /** Minutes of sleep before the pads are switched off, 0 for never. */
    public static int sleepMinutes(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        // The former box, unticked, stays "never"
        return prefs.getInt(SLEEP_MINUTES, prefs.getBoolean("pads_sleep_off", true) ? 20 : 0);
    }

    public static void setSleepMinutes(Context context, int minutes) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putInt(SLEEP_MINUTES, minutes).apply();
    }

    private static final String ON_PAD = "console_pad_on_pad";

    /** Whether a gamepad alone, without television, switches the console's controls off too. */
    public static boolean onPad(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(ON_PAD, false);
    }

    public static void setOnPad(Context context, boolean onPad) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(ON_PAD, onPad).apply();
    }

    /**
     * Whether the console's controls should be off now. Cut as soon as the television is plugged
     * in, before the pad connects, the console makes no copy of that pad.
     */
    public static boolean wanted(Context context) {
        DisplayManager displays = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        return displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).length > 0
                || onPad(context) && BuiltinGamepad.hasExternalGamepad();
    }

    public static void startStream(Context context) {
        cuts = 0;
        cut(context);
    }

    /** Cuts the built-in controls when enabled and wanted. */
    public static synchronized void cut(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        IBinder service = service();
        // The service lives for days: the count starts over after a quiet minute
        if (SystemClock.elapsedRealtime() - lastCut > 60000) {
            cuts = 0;
        }
        if (service == null || !enabled(context) || cuts >= 3 || prefs.contains(SAVED)
                || !wanted(context)) {
            return;
        }
        try {
            StringBuilder before = new StringBuilder();
            for (String key : KEYS) {
                String value = run(service, "settings get system " + key);
                before.append(value.matches("\\d") ? value : "0").append(',');
            }
            if (before.toString().split(",")[1].equals("1")) {
                return; // already disconnected by hand, leave it so
            }
            // Written first: the old setting is restored even if the app dies meanwhile
            prefs.edit().putString(SAVED, before.toString()).commit();
            for (int i = 0; i < KEYS.length; i++) {
                run(service, "settings put system " + KEYS[i] + " " + DISCONNECT[i]);
            }
            cuts++;
            lastCut = SystemClock.elapsedRealtime();
            Journal.add("Console : manette intégrée coupée (avant : " + before + ")");
        } catch (Exception e) {
            Journal.add("Console : impossible de couper la manette, " + e);
        }
    }

    /** Switches the built-in controls back on, in Xbox mode, if we cut them. */
    public static synchronized void restore(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        IBinder service = service();
        if (!prefs.contains(SAVED) || service == null) {
            return;
        }
        try {
            // The switch that brings the controls back goes last, so they come up in Xbox mode
            for (int i : new int[]{0, 2, 1}) {
                run(service, "settings put system " + KEYS[i] + " " + XBOX[i]);
            }
            prefs.edit().remove(SAVED).commit();
            Journal.add("Console : manette intégrée remise");
        } catch (Exception e) {
            Journal.add("Console : impossible de remettre la manette, " + e);
        }
    }

    private ConsolePad() {}
}
