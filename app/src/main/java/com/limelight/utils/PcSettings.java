package com.limelight.utils;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

import com.limelight.R;

import androidx.preference.Preference;
import androidx.preference.PreferenceDataStore;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.TwoStatePreference;

/** What the settings page of a PC keeps for that PC only: sound, screen, codec, launcher folder. */
public final class PcSettings {
    private static final int FOLDER_REQUEST = 7421;
    // Kept if Android rebuilds the screen while its folder picker is open
    private static String folderUuid, folderName;

    /** The lines of the settings page that read and write the value of this PC. */
    public static void bind(PreferenceFragmentCompat page, String uuid) {
        Activity activity = page.requireActivity();
        PreferenceDataStore store = new PreferenceDataStore() {
            @Override
            public String getString(String key, String def) {
                return (String) StreamMode.pcSetting(activity, uuid, key, def);
            }

            @Override
            public boolean getBoolean(String key, boolean def) {
                return (Boolean) StreamMode.pcSetting(activity, uuid, key, def);
            }

            @Override
            public void putString(String key, String value) {
                StreamMode.setPcSetting(activity, uuid, key, value);
            }

            @Override
            public void putBoolean(String key, boolean value) {
                StreamMode.setPcSetting(activity, uuid, key, value);
            }
        };
        for (String key : StreamMode.PC_KEYS) {
            Preference line = page.findPreference(key);
            if (line == null) {
                continue;
            }
            // Already filled with the common value: shows this PC's one instead
            if (line instanceof androidx.preference.ListPreference) {
                androidx.preference.ListPreference list = (androidx.preference.ListPreference) line;
                String value = (String) StreamMode.pcSetting(activity, uuid, key, list.getValue());
                line.setPreferenceDataStore(store);
                list.setValue(value);
            } else if (line instanceof TwoStatePreference) {
                TwoStatePreference box = (TwoStatePreference) line;
                boolean value = (Boolean) StreamMode.pcSetting(activity, uuid, key, box.isChecked());
                line.setPreferenceDataStore(store);
                box.setChecked(value);
            }
        }
    }

    /** The folder in use, as shown under its line. */
    public static String folderSummary(Activity activity, String uuid) {
        String own = LauncherFileSync.ownFolder(activity, uuid);
        return own == null ? activity.getString(R.string.pc_folder_common) : pathOf(own);
    }

    /** Where this PC's launcher files go: its own folder, or the common one of the settings. */
    public static void chooseFolder(Activity activity, String uuid, String name, Runnable moved) {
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
