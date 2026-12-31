package com.limelight.utils;

import android.content.ContentResolver;
import android.content.Context;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Writes .art files into the folder chosen in the settings. */
public final class LauncherFileSync {
    public static final String PREF_FOLDER = "auto_export_folder";

    // One thread, so two list refreshes cannot create the same file twice
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public static void sync(Context context, String hostUuid, String hostName, List<ArtPlanner.App> apps) {
        final Context app = context.getApplicationContext();
        final String folder = PreferenceManager.getDefaultSharedPreferences(app).getString(PREF_FOLDER, null);
        if (folder == null || hostUuid == null || hostName == null || apps.isEmpty()) {
            return;
        }

        EXECUTOR.execute(() -> {
            try {
                int count = write(app.getContentResolver(), Uri.parse(folder), hostUuid, hostName, apps);
                if (count > 0) {
                    toast(app, app.getString(R.string.auto_export_done, count));
                }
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

        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        try (Cursor cursor = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId),
                columns, null, null, null)) {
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
