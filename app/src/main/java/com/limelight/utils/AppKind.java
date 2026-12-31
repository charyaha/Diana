package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.limelight.nvstream.http.NvApp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Everything is a game until it is moved to the other entries, PC by PC. */
public final class AppKind {
    private static final String PREF = "app_other@";

    private AppKind() {
    }

    /**
     * The applications really configured on the PC. Vibepollo adds tiles of its own to the list:
     * resume, terminate, remote input and monitor, virtual display, and a second copy of whatever
     * is already running.
     */
    public static List<NvApp> real(List<NvApp> list) {
        List<NvApp> real = new ArrayList<>();
        for (NvApp app : list) {
            String uuid = app.getAppUUID() == null ? "" : app.getAppUUID().toLowerCase(Locale.ROOT);
            if (!uuid.startsWith("9a1c5a25-58fe-40e0-b9aa-7d3f") &&
                    !uuid.equals("8902cb19-674a-403d-a587-41b092e900ba") &&  // virtual display
                    !uuid.equals("8cb5c136-da67-4f99-b4a1-f9cd35005cf4") &&  // remote input
                    !uuid.equals("e16cbe1b-295d-4632-9a76-ec4180c857d3")) {  // terminate
                real.add(app);
            }
        }
        return real;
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
