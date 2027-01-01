package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.preferences.AppSettings;
import com.limelight.profiles.ProfilesManager;
import com.limelight.profiles.SettingsProfile;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Where the device is (detected or forced) and which picture quality goes with it. */
public final class StreamMode {
    public static final String KEY_WHERE = "app_where";
    public static final String KEY_HOME_RES = "app_home_res";
    public static final String KEY_HOME_FPS = "app_home_fps";
    public static final String KEY_HOME_RATE = "app_home_rate";
    public static final String KEY_AWAY_RES = "app_away_res";
    public static final String KEY_AWAY_FPS = "app_away_fps";
    // 0 means: measured at each launch
    public static final String KEY_AWAY_RATE = "app_away_rate";
    // Result of the last detection, kept in case the process restarts
    private static final String KEY_DETECTED_HOME = "auto_side_home";
    private static final String KEY_MIGRATED = "profiles_migrated";

    public static final String AUTO = "auto";
    private static final String HOME = "home";
    private static final String AWAY = "away";

    /** Ceiling of the speed test, in kbps */
    public static final int AWAY_MAX = 100000;
    public static final int HOME_MAX = 150000;
    private static final int HOME_FALLBACK = 100000;
    private static final int AWAY_FALLBACK = 10000;

    private static final String[] WHERE = {AUTO, HOME, AWAY};
    private static final String[] RESOLUTIONS = {"1280x720", "1920x1080", "2560x1440", "3840x2160"};
    private static final String[] RESOLUTION_NAMES = {"720p", "1080p", "1440p", "2160p"};
    private static final String[] FPS = {"30", "60", "90", "120"};
    private static final int[] HOME_RATES = {0, 5000, 10000, 15000, 20000, 25000, 30000, 35000, 40000, 45000,
            50000, 60000, 70000, 80000, 90000, 100000, 110000, 120000, 130000, 140000, 150000,
            175000, 200000, 250000, 300000};
    private static final int[] AWAY_RATES = {0, 5000, 10000, 15000, 20000, 25000, 30000, 35000, 40000, 45000,
            50000, 60000, 70000, 80000, 90000, 100000, 120000, 150000, 175000, 200000, 250000, 300000};

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private static final String KEY_CURRENT_PC = "current_pc";
    public static final String KEY_FAVORITE_PC = "app_favorite_pc";

    /** The PC whose picture settings are in use. */
    public static void setPc(Context context, String uuid) {
        if (uuid != null) {
            prefs(context).edit().putString(KEY_CURRENT_PC, uuid).apply();
        }
    }

    // Each PC keeps its own values, and starts from the ones set before there were several
    private static String own(Context context, String key) {
        return key + "@" + prefs(context).getString(KEY_CURRENT_PC, "");
    }

    private static String str(Context context, String key, String def) {
        SharedPreferences p = prefs(context);
        return p.getString(own(context, key), p.getString(key, def));
    }

    private static int num(Context context, String key, int def) {
        SharedPreferences p = prefs(context);
        return p.getInt(own(context, key), p.getInt(key, def));
    }

    public static final String KEY_PC_VPN = "app_pc_vpn";

    /** The VPN of the current PC, null for none. */
    public static String vpnName(Context context) {
        return vpnNameFor(context, prefs(context).getString(KEY_CURRENT_PC, ""));
    }

    public static String vpnNameFor(Context context, String uuid) {
        SharedPreferences p = prefs(context);
        keepOldChoice(context, p);
        // The last two are what was chosen before each PC had its own
        String chosen = p.getString(KEY_PC_VPN + "@" + uuid,
                p.getString(KEY_PC_VPN, p.getString(Vpn.KEY_DEFAULT, null)));
        // Tailscale only counts once this PC has been given its Tailscale address
        if (Vpn.TAILSCALE.equals(chosen) && tailscaleAddress(context, uuid) == null) {
            return null;
        }
        return chosen != null && Vpn.names(context).contains(chosen) ? chosen : null;
    }

    /** The Tailscale address typed for this PC, null when Tailscale was never set up for it. */
    public static String tailscaleAddress(Context context, String uuid) {
        return prefs(context).getString("app_tailscale@" + uuid, null);
    }

    public static void setTailscaleAddress(Context context, String uuid, String address) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (address == null) {
            edit.remove("app_tailscale@" + uuid);
        } else {
            edit.putString("app_tailscale@" + uuid, address);
        }
        edit.apply();
    }

    // Once: a single VPN used to apply without being chosen, it stays the choice of the PCs of that time
    private static void keepOldChoice(Context context, SharedPreferences p) {
        if (p.getBoolean("app_vpn_per_pc", false)) {
            return;
        }
        java.util.List<String> names = Vpn.names(context);
        SharedPreferences.Editor edit = p.edit().putBoolean("app_vpn_per_pc", true);
        if (names.size() == 1 && !Vpn.TAILSCALE.equals(names.get(0))
                && !names.contains(p.getString(Vpn.KEY_DEFAULT, ""))) {
            edit.putString(Vpn.KEY_DEFAULT, names.get(0));
        }
        edit.apply();
    }

    /** An empty name means: this PC never uses a VPN. */
    public static void setVpnNameFor(Context context, String uuid, String name) {
        prefs(context).edit().putString(KEY_PC_VPN + "@" + uuid, name).apply();
    }

    public static void setVpnName(Context context, String name) {
        setVpnNameFor(context, prefs(context).getString(KEY_CURRENT_PC, ""), name);
    }

    private static String where(Context context) {
        return str(context, KEY_WHERE, AUTO);
    }

    public static boolean isHomeSide(Context context) {
        String where = where(context);
        return AUTO.equals(where) ? prefs(context).getBoolean(KEY_DETECTED_HOME, true) : HOME.equals(where);
    }

    static void setDetected(Context context, boolean home) {
        prefs(context).edit().putBoolean(KEY_DETECTED_HOME, home).apply();
    }

    // 2.7K was offered for a while, too close to 1440p to keep
    private static String known(String resolution) {
        return "2688x1512".equals(resolution) ? "2560x1440" : resolution;
    }

    private static String homeResolution(Context context) {
        return known(str(context, KEY_HOME_RES, "1920x1080"));
    }

    private static String awayResolution(Context context) {
        return known(str(context, KEY_AWAY_RES, "1920x1080"));
    }

    private static final String KEY_HOME_SHARE = "app_home_share";
    private static final String KEY_AWAY_SHARE = "app_away_share";

    /** Percent of the measured speed that the automatic bitrate uses. */
    public static int autoShare(Context context) {
        return num(context, isHomeSide(context) ? KEY_HOME_SHARE : KEY_AWAY_SHARE, 60);
    }

    public static int homeRate(Context context) {
        return num(context, KEY_HOME_RATE, 100000);
    }

    public static int awayRate(Context context) {
        return num(context, KEY_AWAY_RATE, 0);
    }

    /** One picture setting of one PC, as shown: field 0 is the resolution, 1 the frames, 2 the bitrate. */
    public static String imageValue(Context context, String uuid, boolean home, int field) {
        if (field == 0) {
            return RESOLUTION_NAMES[indexOf(RESOLUTIONS, known(pcString(context, uuid,
                    home ? KEY_HOME_RES : KEY_AWAY_RES, "1920x1080")))];
        }
        if (field == 1) {
            return pcString(context, uuid, home ? KEY_HOME_FPS : KEY_AWAY_FPS, home ? "120" : "60");
        }
        return rateName(context, pcRate(context, uuid, home));
    }

    /** The PC whose page is open. */
    public static String currentPc(Context context) {
        return prefs(context).getString(KEY_CURRENT_PC, "");
    }

    public static void stepImage(Context context, String uuid, boolean home, int field, int by) {
        SharedPreferences p = prefs(context);
        if (field == 2) {
            int[] rates = home ? HOME_RATES : AWAY_RATES;
            int now = pcRate(context, uuid, home);
            int at = 0;
            while (at < rates.length - 1 && rates[at] < now) {
                at++;
            }
            p.edit().putInt((home ? KEY_HOME_RATE : KEY_AWAY_RATE) + "@" + uuid,
                    rates[Math.floorMod(at + by, rates.length)]).apply();
            return;
        }
        String key = field == 0 ? home ? KEY_HOME_RES : KEY_AWAY_RES : home ? KEY_HOME_FPS : KEY_AWAY_FPS;
        String[] values = field == 0 ? RESOLUTIONS : FPS;
        String now = field == 0 ? known(pcString(context, uuid, key, "1920x1080"))
                : pcString(context, uuid, key, home ? "120" : "60");
        p.edit().putString(key + "@" + uuid,
                values[Math.floorMod(indexOf(values, now) + by, values.length)]).apply();
    }

    private static String pcString(Context context, String uuid, String key, String def) {
        SharedPreferences p = prefs(context);
        return p.getString(key + "@" + uuid, p.getString(key, def));
    }

    private static int pcRate(Context context, String uuid, boolean home) {
        SharedPreferences p = prefs(context);
        String key = home ? KEY_HOME_RATE : KEY_AWAY_RATE;
        return p.getInt(key + "@" + uuid, p.getInt(key, home ? 100000 : 0));
    }

    /** Settings that depend on the PC: its sound, its screen. Kept as key@uuid. */
    public static final java.util.List<String> PC_KEYS = java.util.Arrays.asList(
            "list_audio_config", "checkbox_host_audio", "checkbox_enable_sops",
            "checkbox_use_virtual_display", "checkbox_enforce_display_mode", "video_format");

    /** The value of one PC, else the one every PC had before. */
    public static Object pcSetting(Context context, String uuid, String key, Object def) {
        java.util.Map<String, ?> all = prefs(context).getAll();
        Object value = all.containsKey(key + "@" + uuid) ? all.get(key + "@" + uuid) : all.get(key);
        return value == null ? def : value;
    }

    public static void setPcSetting(Context context, String uuid, String key, Object value) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (value instanceof Boolean) {
            edit.putBoolean(key + "@" + uuid, (Boolean) value);
        } else {
            edit.putString(key + "@" + uuid, (String) value);
        }
        edit.apply();
    }

    /** Values laid over the settings, for the side the device is on. */
    public static Map<String, Object> overlay(Context context) {
        Map<String, Object> patch = new LinkedHashMap<>();
        java.util.Map<String, ?> all = prefs(context).getAll();
        for (String key : PC_KEYS) {
            Object value = all.get(own(context, key));
            if (value != null) {
                patch.put(key, value);
            }
        }
        if (isHomeSide(context)) {
            int rate = homeRate(context);
            if (rate == 0) {
                rate = AutoConnect.autoBitrate() > 0 ? AutoConnect.autoBitrate() : HOME_FALLBACK;
            }
            put(patch, homeResolution(context), str(context, KEY_HOME_FPS, "120"), rate);
        } else {
            int rate = awayRate(context);
            if (rate == 0) {
                rate = AutoConnect.autoBitrate() > 0 ? AutoConnect.autoBitrate() : AWAY_FALLBACK;
            }
            put(patch, awayResolution(context), str(context, KEY_AWAY_FPS, "60"), rate);
        }
        return patch;
    }

    private static void put(Map<String, Object> patch, String resolution, String fps, int kbps) {
        patch.put("list_resolution", resolution);
        patch.put("list_fps", fps);
        patch.put("seekbar_bitrate_kbps", kbps);
        patch.put("seekbar_metered_bitrate_kbps", kbps);
        patch.put("seekbar_resolution_scale_factor", 100);
    }

    /** "Local" or "Distance" */
    public static String sideName(Context context) {
        return context.getString(isHomeSide(context) ? R.string.side_home : R.string.side_away);
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }

    private static int indexOf(int[] values, int value) {
        int best = 0;
        for (int i = 0; i < values.length; i++) {
            if (Math.abs(values[i] - value) < Math.abs(values[best] - value)) {
                best = i;
            }
        }
        return best;
    }

    private static String rateName(Context context, int kbps) {
        return kbps == 0 ? context.getString(R.string.rate_auto) : kbps / 1000 + " Mbit/s";
    }

    /** Short text for the button of the games screen */
    public static String summary(Context context) {
        SharedPreferences p = prefs(context);
        boolean home = isHomeSide(context);
        String side = AUTO.equals(where(context)) ? context.getString(R.string.side_auto, sideName(context))
                : sideName(context);
        String resolution = home ? homeResolution(context) : awayResolution(context);
        return side + " · " + RESOLUTION_NAMES[indexOf(RESOLUTIONS, resolution)] + " "
                + str(context, home ? KEY_HOME_FPS : KEY_AWAY_FPS, home ? "120" : "60") + " · "
                + rateName(context, home ? homeRate(context) : awayRate(context));
    }

    private interface Row {
        /** Moves by one step, going round at the ends when asked to. */
        void step(int by, boolean wrap);
        String value();
        /** Opens a finer way to set the line, false when there is none. */
        default boolean edit(Runnable changed) {
            return false;
        }
    }

    private static int move(int index, int by, int length, boolean wrap) {
        int next = index + by;
        return wrap ? (next + length) % length : Math.max(0, Math.min(length - 1, next));
    }

    private static Row list(Context context, String key, String def, String[] values, String[] names) {
        return new Row() {
            private int index() {
                return indexOf(values, str(context, key, def));
            }
            @Override public void step(int by, boolean wrap) {
                prefs(context).edit().putString(own(context, key), values[move(index(), by, values.length, wrap)]).apply();
            }
            @Override public String value() {
                return names[index()];
            }
        };
    }

    private static final int RATE_STEP = 5000;
    private static final int RATE_MAX = 300000;

    private static Row rate(Context context, String key, int def, int[] values) {
        return new Row() {
            private int current() {
                return num(context, key, def);
            }
            @Override public void step(int by, boolean wrap) {
                // The slider allows values in between: go to the next one in that direction
                int current = current();
                int next = by > 0 ? values[values.length - 1] : values[0];
                for (int i = 0; i < values.length; i++) {
                    int candidate = values[by > 0 ? i : values.length - 1 - i];
                    if (by > 0 ? candidate > current : candidate < current) {
                        next = candidate;
                        break;
                    }
                }
                prefs(context).edit().putInt(own(context, key), next).apply();
            }
            @Override public String value() {
                return rateName(context, current());
            }
            @Override public boolean edit(Runnable changed) {
                String shareKey = KEY_HOME_RATE.equals(key) ? KEY_HOME_SHARE : KEY_AWAY_SHARE;
                slide(context, current(), num(context, shareKey, 60), share ->
                        prefs(context).edit().putInt(own(context, shareKey), share).apply(), kbps -> {
                    prefs(context).edit().putInt(own(context, key), kbps).apply();
                    changed.run();
                });
                return true;
            }
        };
    }

    // From "auto" on the far left to 300 Mbit/s, five at a time
    private static void slide(Context context, int current, int share,
                              java.util.function.IntConsumer chosenShare, java.util.function.IntConsumer chosen) {
        Context themed = new android.view.ContextThemeWrapper(context,
                android.R.style.Theme_DeviceDefault_Dialog_Alert);
        LinearLayout column = new LinearLayout(themed);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(themed, 16), dp(themed, 20), dp(themed, 16), dp(themed, 4));

        TextView value = cell(themed, rateName(context, current), 140);
        value.setTextSize(28);
        column.addView(value);

        android.widget.SeekBar bar = new android.widget.SeekBar(themed);
        bar.setMax(RATE_MAX / RATE_STEP);
        bar.setProgress(Math.round(current / (float) RATE_STEP));
        bar.setKeyProgressIncrement(1);
        bar.setPadding(dp(themed, 24), dp(themed, 16), dp(themed, 24), dp(themed, 16));
        // Only for "auto": how much of the measured speed to use, 30 to 100 percent
        LinearLayout margin = new LinearLayout(themed);
        margin.setOrientation(LinearLayout.VERTICAL);
        TextView part = cell(themed, "", 420);
        android.widget.SeekBar shareBar = new android.widget.SeekBar(themed);
        shareBar.setMax(14);
        shareBar.setProgress((share - 30) / 5);
        shareBar.setKeyProgressIncrement(1);
        shareBar.setPadding(dp(themed, 24), dp(themed, 16), dp(themed, 24), dp(themed, 16));
        java.util.function.IntConsumer describe = percent ->
                part.setText(themed.getString(R.string.rate_share, percent, 100 - percent));
        describe.accept(share);
        shareBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seek, int progress, boolean fromUser) {
                describe.accept(30 + progress * 5);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seek) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seek) {}
        });
        margin.addView(part);
        margin.addView(shareBar, new LinearLayout.LayoutParams(dp(themed, 420), LinearLayout.LayoutParams.WRAP_CONTENT));
        margin.setVisibility(current == 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seek, int progress, boolean fromUser) {
                value.setText(rateName(context, progress * RATE_STEP));
                margin.setVisibility(progress == 0 ? android.view.View.VISIBLE : android.view.View.GONE);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seek) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seek) {}
        });
        column.addView(bar, new LinearLayout.LayoutParams(dp(themed, 420), LinearLayout.LayoutParams.WRAP_CONTENT));

        column.addView(margin);

        AlertDialog dialog = com.limelight.ui.Keys.on(new AlertDialog.Builder(themed)
                .setView(column)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    chosenShare.accept(30 + shareBar.getProgress() * 5);
                    chosen.accept(bar.getProgress() * RATE_STEP);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg);
        }
        // The A button confirms straight from the slider
        android.view.View.OnKeyListener confirm = (v, code, event) -> {
            if (code != android.view.KeyEvent.KEYCODE_BUTTON_A && code != android.view.KeyEvent.KEYCODE_DPAD_CENTER) {
                return false;
            }
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            }
            return true;
        };
        bar.setOnKeyListener(confirm);
        shareBar.setOnKeyListener(confirm);
        bar.requestFocus();
    }

    /** Everything about the picture in one window: up and down pick a line, left and right change it. */
    public static void choose(Activity activity, Runnable onChange) {
        Context themed = new android.view.ContextThemeWrapper(activity,
                android.R.style.Theme_DeviceDefault_Dialog_Alert);
        LinearLayout column = new LinearLayout(themed);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(themed, 16);
        column.setPadding(pad, pad / 2, pad, pad / 2);

        String[] where = {activity.getString(R.string.where_auto), activity.getString(R.string.side_home),
                activity.getString(R.string.side_away)};
        addRow(themed, column, R.string.title_where, list(activity, KEY_WHERE, AUTO, WHERE, where), onChange);

        addHeader(themed, column, R.string.side_home);
        addRow(themed, column, R.string.row_resolution,
                list(activity, KEY_HOME_RES, "1920x1080", RESOLUTIONS, RESOLUTION_NAMES), onChange);
        addRow(themed, column, R.string.row_fps, list(activity, KEY_HOME_FPS, "120", FPS, FPS), onChange);
        addRow(themed, column, R.string.row_rate, rate(activity, KEY_HOME_RATE, 100000, HOME_RATES), onChange);

        addHeader(themed, column, R.string.side_away);
        addRow(themed, column, R.string.row_resolution,
                list(activity, KEY_AWAY_RES, "1920x1080", RESOLUTIONS, RESOLUTION_NAMES), onChange);
        addRow(themed, column, R.string.row_fps, list(activity, KEY_AWAY_FPS, "60", FPS, FPS), onChange);
        addRow(themed, column, R.string.row_rate, rate(activity, KEY_AWAY_RATE, 0, AWAY_RATES), onChange);

        ScrollView scroll = new ScrollView(themed);
        scroll.addView(column);
        AlertDialog dialog = com.limelight.ui.Keys.on(new AlertDialog.Builder(themed)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg);
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFFFFFFF);
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }

    private static void addHeader(Context context, LinearLayout column, int title) {
        TextView header = new TextView(context);
        header.setText(title);
        header.setAllCaps(true);
        header.setTextSize(13);
        header.setTextColor(0xFF9A9A9A);
        header.setPadding(dp(context, 8), dp(context, 10), 0, dp(context, 2));
        column.addView(header);
    }

    private static TextView cell(Context context, String text, int width) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(16);
        view.setGravity(android.view.Gravity.CENTER);
        view.setMinWidth(dp(context, width));
        return view;
    }

    private static void addRow(Context context, LinearLayout column, int title, Row row, Runnable onChange) {
        LinearLayout line = new LinearLayout(context);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6));
        line.setFocusable(true);
        line.setClickable(true);

        TextView label = new TextView(context);
        label.setText(title);
        label.setTextSize(16);
        line.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView left = cell(context, "◀", 44);
        TextView value = cell(context, row.value(), 140);
        TextView right = cell(context, "▶", 44);
        line.addView(left);
        line.addView(value);
        line.addView(right);

        java.util.function.BiConsumer<Integer, Boolean> step = (by, wrap) -> {
            row.step(by, wrap);
            value.setText(row.value());
            onChange.run();
        };
        left.setOnClickListener(v -> step.accept(-1, false));
        right.setOnClickListener(v -> step.accept(1, false));
        // A or a touch opens the slider when there is one, else goes round the choices
        line.setOnClickListener(v -> {
            boolean opened = row.edit(() -> {
                value.setText(row.value());
                onChange.run();
            });
            if (!opened) {
                step.accept(1, true);
            }
        });
        line.setOnKeyListener((v, code, event) -> {
            if (code != android.view.KeyEvent.KEYCODE_DPAD_LEFT && code != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                return false;
            }
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                step.accept(code == android.view.KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1, false);
            }
            return true;
        });
        line.setBackgroundResource(R.drawable.mode_row);
        LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        spacing.topMargin = dp(context, 4);
        // Background resources bring their own padding
        line.setPadding(dp(context, 14), dp(context, 8), dp(context, 8), dp(context, 8));
        column.addView(line, spacing);
    }

    /** Once: keeps the settings of the home profile now that profiles are gone. */
    public static void migrateProfiles(Context context) {
        SharedPreferences base = prefs(context);
        if (base.getBoolean(KEY_MIGRATED, false)) {
            return;
        }
        ProfilesManager manager = ProfilesManager.getInstance();
        SettingsProfile source = manager.getActive();
        for (SettingsProfile profile : manager.getProfiles()) {
            if (profile.getOptions() != null &&
                    AutoConnect.TYPE_LOCAL.equals(profile.getOptions().get(AutoConnect.KEY_TYPE))) {
                source = profile;
                break;
            }
        }

        SharedPreferences.Editor editor = base.edit();
        if (source != null && source.getOptions() != null) {
            Map<String, ?> current = base.getAll();
            for (Map.Entry<String, ?> option : source.getOptions().entrySet()) {
                String key = option.getKey();
                Object value = option.getValue();
                if (AppSettings.KEYS.contains(key) || AutoConnect.KEY_TYPE.equals(key) ||
                        AutoConnect.KEY_AUTO_BITRATE.equals(key)) {
                    continue;
                }
                // Numbers come back from the profile file as doubles
                if (value instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) value);
                } else if (value instanceof String) {
                    editor.putString(key, (String) value);
                } else if (value instanceof Number) {
                    Object old = current.get(key);
                    if (old instanceof Float) {
                        editor.putFloat(key, ((Number) value).floatValue());
                    } else if (old instanceof Long) {
                        editor.putLong(key, ((Number) value).longValue());
                    } else {
                        editor.putInt(key, ((Number) value).intValue());
                    }
                } else if (value instanceof Collection) {
                    HashSet<String> set = new HashSet<>();
                    for (Object item : (Collection<?>) value) {
                        set.add(String.valueOf(item));
                    }
                    editor.putStringSet(key, set);
                }
            }
        }
        editor.putBoolean(KEY_MIGRATED, true).apply();
        manager.setActive(null);
    }

    private StreamMode() {}
}
