package com.limelight.utils;

import android.app.Activity;
import android.app.Dialog;

import com.limelight.R;
import com.limelight.ui.GameDialog;

import java.util.ArrayList;
import java.util.List;

/** What is set for one PC: picture, sound, screen, VPN and launcher folder. */
public final class PcSettings {
    /** @param folder chooses the launcher folder, null for a PC not yet paired */
    public static Dialog show(Activity activity, String uuid, String name, Runnable folder) {
        return show(activity, uuid, name, folder, 0);
    }

    private static Dialog show(Activity activity, String uuid, String name, Runnable folder, int start) {
        List<GameDialog.Option> options = new ArrayList<>();
        options.add(new GameDialog.Option(activity.getString(R.string.title_picture), () -> {
            StreamMode.setPc(activity, uuid);
            StreamMode.choose(activity, () -> { });
        }));
        Runnable[] again = new Runnable[1];
        list(activity, uuid, options, R.string.pc_audio, "list_audio_config", "2",
                R.array.audio_config_names, R.array.audio_config_values, again);
        toggle(activity, uuid, options, R.string.pc_host_audio, "checkbox_host_audio", false, again);
        toggle(activity, uuid, options, R.string.pc_sops, "checkbox_enable_sops", true, again);
        toggle(activity, uuid, options, R.string.pc_vdisplay, "checkbox_use_virtual_display", false, again);
        toggle(activity, uuid, options, R.string.pc_display_mode, "checkbox_enforce_display_mode", false, again);
        list(activity, uuid, options, R.string.pc_codec, "video_format", "auto",
                R.array.video_format_names, R.array.video_format_values, again);
        options.add(new GameDialog.Option(activity.getString(R.string.title_pc_vpn),
                () -> VpnMenu.show(activity, uuid, name)));
        if (folder != null) {
            String own = LauncherFileSync.ownFolder(activity, uuid);
            options.add(new GameDialog.Option(activity.getString(R.string.pc_folder),
                    own == null ? activity.getString(R.string.pc_folder_common) : folderName(own), folder));
        }
        Dialog dialog = GameDialog.showSettings(activity, name, activity.getString(R.string.pc_settings),
                start, options);
        // A changed line opens the list again on itself
        again[0] = () -> show(activity, uuid, name, folder, changed);
        return dialog;
    }

    // The line being changed: a gamepad must not be sent back to the top
    private static int changed;

    private static void toggle(Activity activity, String uuid, List<GameDialog.Option> options, int label,
                               String key, boolean def, Runnable[] again) {
        boolean on = (Boolean) StreamMode.pcSetting(activity, uuid, key, def);
        int line = options.size();
        options.add(new GameDialog.Option(activity.getString(label),
                activity.getString(on ? R.string.pc_yes : R.string.pc_no), () -> {
            StreamMode.setPcSetting(activity, uuid, key, !on);
            changed = line;
            again[0].run();
        }));
    }

    private static void list(Activity activity, String uuid, List<GameDialog.Option> options, int label,
                             String key, String def, int names, int values, Runnable[] again) {
        String[] shown = activity.getResources().getStringArray(names);
        String[] kept = activity.getResources().getStringArray(values);
        String value = (String) StreamMode.pcSetting(activity, uuid, key, def);
        int at = Math.max(0, java.util.Arrays.asList(kept).indexOf(value));
        int line = options.size();
        options.add(new GameDialog.Option(activity.getString(label), shown[at], () -> {
            StreamMode.setPcSetting(activity, uuid, key, kept[(at + 1) % kept.length]);
            changed = line;
            again[0].run();
        }));
    }

    static String folderName(String tree) {
        String path = android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(tree));
        return path.substring(path.indexOf(':') + 1);
    }

    private PcSettings() {}
}
