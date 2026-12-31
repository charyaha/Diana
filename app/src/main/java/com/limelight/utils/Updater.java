package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.limelight.BuildConfig;
import com.limelight.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/**
 * Updates the app from the releases of the GitHub project, betas included. Each release carries
 * a version.json next to its APKs. Android itself refuses a package that is not signed with the
 * same key as the installed one.
 */
public final class Updater {
    static String releases = "https://api.github.com/repos/charyaha/Diana/releases?per_page=10";
    // GitHub limits anonymous requests: the quiet check is not repeated at every screen
    private static final long QUIET_EVERY_MS = 60 * 60 * 1000L;
    private static volatile Release known;
    private static volatile long asked;

    static final class Release {
        final int code;
        final String name;
        final Map<String, String> files;

        Release(int code, String name, Map<String, String> files) {
            this.code = code;
            this.name = name;
            this.files = files;
        }
    }

    /** The newest release that can be installed. */
    static Release latest() throws IOException, JSONException {
        JSONArray all = new JSONArray(read(releases));
        for (int i = 0; i < all.length(); i++) {
            JSONObject release = all.getJSONObject(i);
            if (release.optBoolean("draft")) {
                continue;
            }
            JSONArray assets = release.getJSONArray("assets");
            Map<String, String> files = new HashMap<>();
            for (int a = 0; a < assets.length(); a++) {
                JSONObject asset = assets.getJSONObject(a);
                files.put(asset.getString("name"), asset.getString("browser_download_url"));
            }
            if (files.containsKey("version.json")) {
                JSONObject version = new JSONObject(read(files.get("version.json")));
                return new Release(version.getInt("versionCode"), version.getString("versionName"), files);
            }
        }
        throw new IOException("No release");
    }

    private static String read(String address) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        download(address, bytes);
        return bytes.toString("UTF-8");
    }

    public static void check(Activity activity) {
        toast(activity, activity.getString(R.string.update_checking));
        new Thread(() -> {
            try {
                Release latest = latest();
                known = latest;
                int code = latest.code;
                String name = latest.name;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) {
                        return;
                    }
                    if (code <= BuildConfig.VERSION_CODE) {
                        toast(activity, activity.getString(R.string.update_none, BuildConfig.VERSION_NAME));
                        return;
                    }
                    new AlertDialog.Builder(activity)
                            .setTitle(activity.getString(R.string.update_available, name))
                            .setPositiveButton(R.string.update_install, (d, w) -> install(activity))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
            } catch (Exception e) {
                Journal.add("Mise à jour : " + e);
                toast(activity, activity.getString(R.string.update_failed));
            }
        }).start();
    }

    /** Quietly looks for a newer version and only reports one. */
    public static void lookFor(Activity activity, Runnable found) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (known == null && asked != 0 && now - asked < QUIET_EVERY_MS) {
            return;
        }
        if (known != null && now - asked < QUIET_EVERY_MS) {
            if (known.code > BuildConfig.VERSION_CODE) {
                activity.runOnUiThread(found);
            }
            return;
        }
        asked = now;
        new Thread(() -> {
            try {
                known = latest();
                if (known.code > BuildConfig.VERSION_CODE) {
                    activity.runOnUiThread(found);
                }
            } catch (Exception e) {
                Journal.add("Mise à jour : " + e);
            }
        }).start();
    }

    public static void install(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !activity.getPackageManager().canRequestPackageInstalls()) {
            toast(activity, activity.getString(R.string.update_allow));
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }

        toast(activity, activity.getString(R.string.update_downloading));
        new Thread(() -> {
            try {
                File apk = new File(activity.getCacheDir(), "diana-update.apk");
                String file = Build.SUPPORTED_ABIS[0].startsWith("arm64") ? "Diana-arm64.apk" : "Diana-32bits.apk";
                String address = latest().files.get(file);
                if (address == null) {
                    throw new IOException("No " + file);
                }
                try (OutputStream out = new FileOutputStream(apk)) {
                    download(address, out);
                }
                Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apk);
                activity.runOnUiThread(() -> activity.startActivity(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
            } catch (Exception e) {
                Journal.add("Mise à jour : " + e);
                toast(activity, activity.getString(R.string.update_failed));
            }
        }).start();
    }

    private static void download(String address, OutputStream out) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(15000);
        connection.setUseCaches(false);
        try (InputStream in = connection.getInputStream()) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) >= 0) {
                out.write(buffer, 0, n);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void toast(Activity activity, String text) {
        activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_LONG).show());
    }

    private Updater() {}
}
