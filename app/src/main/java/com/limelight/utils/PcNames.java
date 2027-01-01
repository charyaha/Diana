package com.limelight.utils;

import android.content.Context;

import androidx.preference.PreferenceManager;

/** The name given to a PC on this console, which replaces the one the PC announces. */
public final class PcNames {
    public static String of(Context context, String uuid, String announced) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString("pc_name_" + uuid, announced);
    }

    /** An empty name goes back to the one of the PC. */
    public static void set(Context context, String uuid, String name) {
        String clean = name.trim();
        android.content.SharedPreferences.Editor edit =
                PreferenceManager.getDefaultSharedPreferences(context).edit();
        if (clean.isEmpty()) {
            edit.remove("pc_name_" + uuid);
        } else {
            edit.putString("pc_name_" + uuid, clean);
        }
        edit.apply();
    }

    private PcNames() {}
}
