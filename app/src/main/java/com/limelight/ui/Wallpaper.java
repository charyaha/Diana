package com.limelight.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.widget.Toast;

import androidx.preference.PreferenceManager;

import com.limelight.LimeLog;
import com.limelight.R;

/** The choice of what is behind the PCs. */
public final class Wallpaper {
    public static String current(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getString(DianaSky.PREF, DianaSky.AUTO);
    }

    private static void set(Context context, String value) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(DianaSky.PREF, value).apply();
    }

    /** @param pick opens the search for a picture, whose answer goes to {@link #imported} */
    public static void choose(Activity activity, Runnable pick) {
        String[] values = {DianaSky.AUTO, DianaSky.LANDSCAPE, DianaSky.PLAIN, DianaSky.PICTURE};
        String[] names = {activity.getString(R.string.wallpaper_games), activity.getString(R.string.wallpaper_diana),
                activity.getString(R.string.wallpaper_plain), activity.getString(R.string.wallpaper_picture)};
        Keys.on(new AlertDialog.Builder(activity)
                .setTitle(R.string.wallpaper_change)
                .setSingleChoiceItems(names, java.util.Arrays.asList(values).indexOf(current(activity)),
                        (dialog, which) -> {
                            dialog.dismiss();
                            if (DianaSky.PICTURE.equals(values[which])) {
                                pick.run();
                            } else {
                                set(activity, values[which]);
                            }
                        })
                .show());
    }

    public static void imported(Activity activity, Uri source) {
        new Thread(() -> {
            boolean copied = false;
            try (java.io.InputStream in = activity.getContentResolver().openInputStream(source);
                 java.io.OutputStream out = new java.io.FileOutputStream(DianaSky.picture(activity))) {
                byte[] part = new byte[65536];
                int read;
                while ((read = in.read(part)) > 0) {
                    out.write(part, 0, read);
                }
                copied = true;
            } catch (java.io.IOException | RuntimeException e) {
                LimeLog.warning("Fond d'écran illisible : " + e);
            }
            boolean done = copied;
            activity.runOnUiThread(() -> {
                if (done) {
                    set(activity, DianaSky.PICTURE);
                } else {
                    Toast.makeText(activity, R.string.wallpaper_failed, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private Wallpaper() {}
}
