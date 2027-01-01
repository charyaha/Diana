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
    SettingsTabs(PreferenceGroup screen, boolean advanced) {
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference item = screen.getPreference(i);
            if (item instanceof PreferenceGroup) {
                PreferenceGroup category = (PreferenceGroup) item;
                category.setInitialExpandedChildrenCount(Integer.MAX_VALUE);
                if (!category.isVisible()) {
                    continue;
                }
                for (int j = 0; j < category.getPreferenceCount(); j++) {
                    add(category.getPreference(j), category, advanced);
                }
            } else {
                add(item, null, advanced);
            }
        }
        // A category left with nothing on this screen has no title to show
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference item = screen.getPreference(i);
            if (item instanceof PreferenceGroup
                    && entries.stream().noneMatch(entry -> entry.category == item)) {
                item.setVisible(false);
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

    private void add(Preference preference, PreferenceGroup category, boolean advanced) {
        if (!preference.isVisible()) {
            return;
        }
        int tab = tabOf(preference.getKey(), category == null ? null : category.getKey());
        // Touch, keyboard and the rarely touched options have their own page
        if (advanced == (tab == TOUCH || tab == ADVANCED)) {
            entries.add(new Entry(preference, category, tab));
        } else {
            preference.setVisible(false);
        }
    }

    // What a player meets while a game runs or once it is left
    private static final Set<String> IN_GAME = new HashSet<>(Arrays.asList(
            "checkbox_enable_floating_button", "checkbox_enable_post_stream_toast",
            "checkbox_full_screen", "checkbox_show_overlay_zoom_toggle_button",
            "checkbox_remember_zoom_pan", "checkbox_enable_pip", "checkbox_enable_audiofx"));
    private static final Set<String> KEYBOARD = new HashSet<>(Arrays.asList(
            "seekbar_keyboard_axi_opacity", "onscreen_keyboard_autofit", "seekbar_onscreen_keyboard_height",
            "seekbar_onscreen_keyboard_width", "list_onscreen_keyboard_align_mode",
            "checkbox_enable_sticky_modifier_key_virtual_keyboard", "option_reset_osc",
            "option_reset_osc_preference", "import_keyboard_file", "export_keyboard_file",
            "import_special_button_file", "option_help_custom_keys"));
    private static final Set<String> SUPPORT = new HashSet<>(Arrays.asList(
            "app_update", "app_journal", "app_version", "pref_debug_info", "share_performance_logs",
            "option_view_shared_pref_logs", "option_software_release", "option_follow_update"));

    private static int tabOf(String key, String category) {
        if (SUPPORT.contains(key)) {
            return HELP;
        }
        if ("category_gamepad_settings".equals(category)) {
            return PADS;
        }
        if (KEYBOARD.contains(key) || "category_input_settings".equals(category)
                || "category_onscreen_controls".equals(category)
                || "category_special_key_layout".equals(category)
                || "category_virtual_trackpad_settings".equals(category)) {
            return TOUCH;
        }
        if (IN_GAME.contains(key) || "category_perf_monitor_settings".equals(category)) {
            return IN_GAME_TAB;
        }
        if ("category_video_settings".equals(category) || "category_advanced_settings".equals(category)
                || "category_audio".equals(category) || "category_host".equals(category)
                || "category_clipboard".equals(category) || "category_mode".equals(category)) {
            return ADVANCED;
        }
        return GENERAL;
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
