package com.limelight.preferences;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.limelight.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

/** Tabs above the settings: only the options of the chosen one are listed. */
final class SettingsTabs {
    private static final int GENERAL = 0, IMAGE = 1, SOUND = 2, PADS = 3, TOUCH = 5, IN_GAME_TAB = 4,
            ADVANCED = 6, VPN = 7, HELP = 8;
    private static final int[] TITLES = {R.string.tab_general, R.string.tab_image, R.string.tab_sound,
            R.string.tab_pads, R.string.tab_ingame, R.string.tab_touch_keys, R.string.tab_advanced,
            R.string.tab_vpn, R.string.tab_help};
    // Video options few people touch
    private static final Set<String> EXPERT = new HashSet<>(Arrays.asList(
            "render_mode_list", "parallax_depth", "convergence_ratio", "balance_shift",
            "pref_low_latency_frame_balance", "checkbox_ultra_low_latency", "checkbox_forceTightThresholds"));

    private static final class Entry {
        final Preference preference;
        final PreferenceGroup category;
        final int tab;

        Entry(Preference preference, PreferenceGroup category, int tab) {
            this.preference = preference;
            this.category = category;
            this.tab = tab;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final List<Integer> tabs = new ArrayList<>();
    private final List<TextView> buttons = new ArrayList<>();

    /** To call once everything that must stay hidden is hidden: those never come back. */
    SettingsTabs(PreferenceGroup screen, boolean pcScreen) {
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference item = screen.getPreference(i);
            if (item instanceof PreferenceGroup) {
                PreferenceGroup category = (PreferenceGroup) item;
                category.setInitialExpandedChildrenCount(Integer.MAX_VALUE);
                if (!category.isVisible()) {
                    continue;
                }
                for (int j = 0; j < category.getPreferenceCount(); j++) {
                    add(category.getPreference(j), category, pcScreen);
                }
            } else {
                add(item, null, pcScreen);
            }
        }
        for (int tab = GENERAL; tab <= HELP; tab++) {
            for (Entry entry : entries) {
                if (entry.tab == tab) {
                    tabs.add(tab);
                    break;
                }
            }
        }
    }

    private void add(Preference preference, PreferenceGroup category, boolean pcScreen) {
        if (preference.isVisible()) {
            entries.add(new Entry(preference, category, tabOf(preference.getKey(),
                    category == null ? null : category.getKey(), pcScreen)));
        }
    }

    // What a player meets while a game runs or once it is left
    private static final Set<String> IN_GAME = new HashSet<>(Arrays.asList(
            "auto_close_minutes", "checkbox_enable_quit_dialog", "checkbox_enable_floating_button",
            "checkbox_enable_post_stream_toast"));
    // The on-screen keyboard goes with the other ways of typing and touching
    private static final Set<String> KEYBOARD = new HashSet<>(Arrays.asList(
            "seekbar_keyboard_axi_opacity", "onscreen_keyboard_autofit", "seekbar_onscreen_keyboard_height",
            "seekbar_onscreen_keyboard_width", "list_onscreen_keyboard_align_mode",
            "checkbox_enable_sticky_modifier_key_virtual_keyboard", "option_reset_osc",
            "option_reset_osc_preference", "import_keyboard_file", "export_keyboard_file",
            "import_special_button_file", "option_help_custom_keys"));
    private static final Set<String> SUPPORT = new HashSet<>(Arrays.asList(
            "app_update", "app_journal", "app_version", "pref_debug_info", "share_performance_logs",
            "option_view_shared_pref_logs", "option_software_release", "option_follow_update"));

    private static int tabOf(String key, String category, boolean pcScreen) {
        if (SUPPORT.contains(key)) {
            return HELP;
        }
        if ("app_pc_vpn".equals(key) || "category_app_vpn".equals(category)) {
            return VPN;
        }
        if ("category_gamepad_settings".equals(category)) {
            return PADS;
        }
        if (KEYBOARD.contains(key)) {
            return TOUCH;
        }
        // The application's own screen has few options: the rest goes together
        if (!pcScreen) {
            return GENERAL;
        }
        if (IN_GAME.contains(key) || "category_perf_monitor_settings".equals(category)) {
            return IN_GAME_TAB;
        }
        if ("category_mode".equals(category)) {
            return IMAGE;
        }
        if ("category_video_settings".equals(category)) {
            return EXPERT.contains(key) ? ADVANCED : IMAGE;
        }
        if ("category_audio".equals(category) || "category_host".equals(category)) {
            return SOUND;
        }
        if ("category_input_settings".equals(category) || "category_onscreen_controls".equals(category)
                || "category_special_key_layout".equals(category)
                || "category_virtual_trackpad_settings".equals(category)) {
            return TOUCH;
        }
        return ADVANCED;
    }

    int count() {
        return tabs.size();
    }

    void show(int position) {
        if (tabs.isEmpty()) {
            return;
        }
        int tab = tabs.get(position);
        Set<PreferenceGroup> used = new HashSet<>();
        for (Entry entry : entries) {
            entry.preference.setVisible(entry.tab == tab);
            if (entry.tab == tab && entry.category != null) {
                used.add(entry.category);
            }
        }
        for (Entry entry : entries) {
            if (entry.category != null) {
                entry.category.setVisible(used.contains(entry.category));
            }
        }
        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).setActivated(i == position);
        }
    }

    void focus(int position) {
        if (position < buttons.size()) {
            buttons.get(position).requestFocus();
        }
    }

    View bar(Context context, java.util.function.IntConsumer chosen) {
        float dp = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        row.setPadding((int) (12 * dp), (int) (8 * dp), (int) (12 * dp), (int) (8 * dp));
        buttons.clear();
        for (int i = 0; i < tabs.size(); i++) {
            int position = i;
            TextView button = new TextView(context);
            button.setText(TITLES[tabs.get(i)]);
            button.setTextSize(15);
            button.setTextColor(0xFFFFFFFF);
            button.setGravity(Gravity.CENTER);
            button.setPadding((int) (18 * dp), 0, (int) (18 * dp), 0);
            button.setBackgroundResource(R.drawable.bar_tab);
            button.setFocusable(true);
            button.setClickable(true);
            button.setOnClickListener(v -> chosen.accept(position));
            row.addView(button, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (38 * dp)));
            buttons.add(button);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        return scroll;
    }
}
