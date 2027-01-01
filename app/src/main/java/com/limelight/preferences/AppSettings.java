package com.limelight.preferences;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;


import com.limelight.utils.AutoConnect;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The options of the application itself, never taken from an old profile. */
public final class AppSettings {
    public static final Set<String> KEYS = new HashSet<>(Arrays.asList(
            AutoConnect.KEY_APP_TUNNELS, AutoConnect.KEY_VPN_AUTO, "auto_export_folder", "builtin_gamepad",
            "checkbox_usb_driver", "checkbox_usb_bind_all",
            "key_glyphs", "app_shortcuts", "app_wallpaper", "list_languages", "checkbox_disable_warnings",
            "import_keyboard_file", "export_keyboard_file", "option_reset_osc",
            "option_reset_osc_preference", "import_special_button_file", "option_help_custom_keys",
            "share_performance_logs", "option_view_shared_pref_logs",
            "pref_debug_info", "option_software_release", "option_follow_update", "app_version", "app_journal", "app_update", "app_where", "app_picture", "app_pc_vpn", "app_home_res", "app_home_fps", "app_home_rate",
            "app_away_res", "app_away_fps", "app_away_rate"));

    /** Of the application, but looked for from a PC's games too: shown on both screens. */
    private static final Set<String> BOTH = new HashSet<>(Arrays.asList("app_shortcuts"));

    /**
     * The main screen holds the application, a PC's screen holds what it streams with.
     * Hides rather than removes: the settings code still looks these entries up.
     */
    public static boolean filter(PreferenceGroup group, boolean pcScreen) {
        boolean anyVisible = false;
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference pref = group.getPreference(i);
            if (pref instanceof PreferenceGroup) {
                boolean visible = filter((PreferenceGroup) pref, pcScreen);
                pref.setVisible(visible && pref.isVisible());
            } else {
                boolean application = KEYS.contains(pref.getKey()) && !"app_picture".equals(pref.getKey())
                        && !"app_pc_vpn".equals(pref.getKey());
                if (application == pcScreen && !BOTH.contains(pref.getKey())) {
                    pref.setVisible(false);
                }
            }
            anyVisible |= pref.isVisible();
        }
        return anyVisible;
    }

    private AppSettings() {}
}
