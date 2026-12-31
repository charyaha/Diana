package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import java.util.HashSet;
import java.util.Set;

/** Everything is a game until it is moved to the other entries, PC by PC. */
public final class AppKind {
    private static final String PREF = "app_other@";

    private AppKind() {
    }

    private static String key(String appUuid, String name) {
        return appUuid == null || appUuid.isEmpty() ? String.valueOf(name).trim() : appUuid;
    }

    public static boolean isOther(Context context, String hostUuid, String appUuid, String name) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getStringSet(PREF + hostUuid, new HashSet<>()).contains(key(appUuid, name));
    }

    public static void setOther(Context context, String hostUuid, String appUuid, String name, boolean other) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> set = new HashSet<>(prefs.getStringSet(PREF + hostUuid, new HashSet<>()));
        if (other) {
            set.add(key(appUuid, name));
        } else {
            set.remove(key(appUuid, name));
        }
        prefs.edit().putStringSet(PREF + hostUuid, set).apply();
    }
}
