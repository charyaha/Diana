package com.limelight.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.provider.DocumentsContract;
import android.widget.Toast;

import com.limelight.LimeLog;
import com.limelight.R;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Writes .art files into the folder chosen in the settings. */
public final class LauncherFileSync {
    public static final String PREF_FOLDER = "auto_export_folder";

    // One thread, so two list refreshes cannot create the same file twice
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    // A PC can have its own folder; without one it uses the common one of the settings
    public static String ownFolder(Context context, String hostUuid) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_FOLDER + "_" + hostUuid, null);
    }

    public static String folder(Context context, String hostUuid) {
        String own = ownFolder(context, hostUuid);
        return own != null ? own
                : PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_FOLDER, null);
    }

    /** @param chosen null to go back to the common folder */
    public static void setOwnFolder(Context context, String hostUuid, String chosen) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String before = folder(context, hostUuid);
        Set<String> left = new HashSet<>(prefs.getStringSet(oldKey(hostUuid), Collections.emptySet()));
        SharedPreferences.Editor edit = prefs.edit();
        if (chosen == null) {
            edit.remove(PREF_FOLDER + "_" + hostUuid);
        } else {
            edit.putString(PREF_FOLDER + "_" + hostUuid, chosen);
        }
        String after = chosen != null ? chosen : prefs.getString(PREF_FOLDER, null);
        if (before != null) {
            left.add(before);
        }
        // Without a folder any more, the files stay where they are
        if (after == null) {
            left.clear();
        } else {
            left.remove(after);
        }
        edit.putStringSet(oldKey(hostUuid), left).apply();
    }

    static String oldKey(String hostUuid) {
        return "auto_export_old_" + hostUuid;
    }

    public static void sync(Context context, String hostUuid, String hostName, List<ArtPlanner.App> apps) {
        final Context app = context.getApplicationContext();
        if (hostUuid == null || hostName == null || apps.isEmpty()) {
            return;
        }
        final String folder = folder(app, hostUuid);
        if (folder == null) {
            return;
        }

        EXECUTOR.execute(() -> {
            try {
                int count = write(app.getContentResolver(), Uri.parse(folder), hostUuid, hostName, apps);
                if (count > 0) {
                    toast(app, app.getString(R.string.auto_export_done, count));
                }
                // Only once the new folder is written
                leave(app, hostUuid, folder);
            } catch (Exception e) {
                LimeLog.warning("Launcher file sync failed: " + e);
                toast(app, app.getString(R.string.auto_export_failed));
            }
        });
    }

    private static void toast(Context context, String text) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }

    private static int write(ContentResolver resolver, Uri tree, String hostUuid, String hostName,
                             List<ArtPlanner.App> apps) throws IOException {
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        Map<String, String> contents = new LinkedHashMap<>();
        Map<String, Uri> uris = new LinkedHashMap<>();
        list(resolver, tree, contents, uris);

        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
        int count = 0;
        // Deleted first, so a game exported again takes its file name back
        for (String name : ArtPlanner.stale(contents, hostUuid, apps)) {
            if (!DocumentsContract.deleteDocument(resolver, uris.get(name))) {
                throw new IOException("Cannot delete " + name);
            }
            contents.remove(name);
            count++;
        }
        for (ArtPlanner.Write w : ArtPlanner.plan(contents, hostUuid, hostName, apps)) {
            Uri target = w.create
                    ? DocumentsContract.createDocument(resolver, root, "application/octet-stream", w.fileName)
                    : uris.get(w.fileName);
            if (target == null) {
                throw new IOException("Cannot create " + w.fileName);
            }
            try (OutputStream out = resolver.openOutputStream(target, "wt")) {
                if (out == null) {
                    throw new IOException("Cannot write " + w.fileName);
                }
                out.write(w.content.getBytes(StandardCharsets.UTF_8));
            }
            count++;
        }
        return count;
    }

    private static void list(ContentResolver resolver, Uri tree, Map<String, String> contents,
                             Map<String, Uri> uris) throws IOException {
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        try (Cursor cursor = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree)), columns, null, null, null)) {
            if (cursor == null) {
                throw new IOException("Cannot list folder");
            }
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                if (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".art")) {
                    continue;
                }
                Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0));
                uris.put(name, uri);
                contents.put(name, read(resolver, uri));
            }
        }
    }

    /** Removes this PC's files from the folders it no longer uses, and nothing else. */
    private static void leave(Context context, String hostUuid, String current) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Set<String> left = new HashSet<>(prefs.getStringSet(oldKey(hostUuid), Collections.emptySet()));
        if (left.isEmpty()) {
            return;
        }
        for (String old : new java.util.ArrayList<>(left)) {
            if (!old.equals(current)) {
                try {
                    ContentResolver resolver = context.getContentResolver();
                    Map<String, String> contents = new LinkedHashMap<>();
                    Map<String, Uri> uris = new LinkedHashMap<>();
                    list(resolver, Uri.parse(old), contents, uris);
                    for (String name : ArtPlanner.ofHost(contents, hostUuid)) {
                        DocumentsContract.deleteDocument(resolver, uris.get(name));
                    }
                } catch (Exception e) {
                    // The folder is gone or no longer readable: nothing to tidy
                    LimeLog.warning("Old launcher folder not tidied: " + e);
                }
            }
            left.remove(old);
        }
        prefs.edit().putStringSet(oldKey(hostUuid), left).apply();
    }

    private static String read(ContentResolver resolver, Uri uri) throws IOException {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Cannot read " + uri);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int n;
            while (bytes.size() < 8192 && (n = in.read(buffer)) > 0) {
                bytes.write(buffer, 0, n);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
