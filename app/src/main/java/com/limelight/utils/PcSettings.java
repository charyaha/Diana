package com.limelight.utils;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.ui.GameDialog;

import java.util.ArrayList;
import java.util.List;

/** What is set for one PC: picture, sound, screen, VPN and launcher folder. */
public final class PcSettings {
    private static final int FOLDER_REQUEST = 7421;
    // Kept if Android rebuilds the screen while its folder picker is open
    private static String folderUuid, folderName;

    /** @param moved the launcher files now go elsewhere */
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
        String own = LauncherFileSync.ownFolder(activity, uuid);
        options.add(new GameDialog.Option(activity.getString(R.string.pc_folder),
                own == null ? activity.getString(R.string.pc_folder_common) : pathOf(own),
                () -> chooseFolder(activity, uuid, name, folder)));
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

    /** Where this PC's launcher files go: its own folder, or the common one of the settings. */
    private static void chooseFolder(Activity activity, String uuid, String name, Runnable moved) {
        folderUuid = uuid;
        folderName = name;
        String own = LauncherFileSync.ownFolder(activity, uuid);
        if (own == null) {
            pickFolder(activity);
            return;
        }
        com.limelight.ui.Keys.on(new android.app.AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.pc_folder) + " · " + name)
                .setMessage(pathOf(own))
                .setPositiveButton(R.string.auto_export_change, (d, w) -> pickFolder(activity))
                .setNegativeButton(R.string.pc_folder_common, (d, w) -> {
                    LauncherFileSync.setOwnFolder(activity, uuid, null);
                    moved.run();
                })
                .show());
    }

    private static void pickFolder(Activity activity) {
        try {
            Toast.makeText(activity, activity.getString(R.string.pc_folder_pick, folderName),
                    Toast.LENGTH_LONG).show();
            activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER_REQUEST);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.auto_export_failed, Toast.LENGTH_LONG).show();
        }
    }

    /** @return true if a folder was just chosen */
    public static boolean folderPicked(Activity activity, int requestCode, int resultCode, Intent data) {
        if (requestCode != FOLDER_REQUEST || resultCode != Activity.RESULT_OK || data == null
                || data.getData() == null || folderUuid == null) {
            return false;
        }
        activity.getContentResolver().takePersistableUriPermission(data.getData(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        LauncherFileSync.setOwnFolder(activity, folderUuid, data.getData().toString());
        Toast.makeText(activity, activity.getString(R.string.pc_folder_done, folderName),
                Toast.LENGTH_LONG).show();
        return true;
    }

    static String pathOf(String tree) {
        String path = android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(tree));
        return path.substring(path.indexOf(':') + 1);
    }

    private PcSettings() {}
}
