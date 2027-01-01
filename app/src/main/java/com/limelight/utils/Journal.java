package com.limelight.utils;

import android.content.Context;

import com.limelight.LimeLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** A small log kept on the device, to see afterwards where a launch stopped. */
public final class Journal {
    private static final int MAX_BYTES = 200_000;
    private static File file;

    public static void start(Context context) {
        file = new File(context.getFilesDir(), "journal.txt");

        Logger.getLogger(LimeLog.class.getName()).addHandler(new Handler() {
            @Override public void publish(LogRecord record) {
                add(record.getMessage());
            }
            @Override public void flush() {}
            @Override public void close() {}
        });

        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            StringWriter trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            add("PLANTAGE " + trace);
            mark();
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
        add("---- Diana " + com.limelight.BuildConfig.VERSION_NAME + " ----");
        nativeCrash(context);
    }

    private static final String CRASH = "plantage";

    /** A crash in the C code or a freeze never reaches the handler above: Android 11 remembers it. */
    private static void nativeCrash(Context context) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return;
        }
        try {
            android.app.ActivityManager manager =
                    (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            java.util.List<android.app.ApplicationExitInfo> exits =
                    manager.getHistoricalProcessExitReasons(null, 0, 1);
            if (exits.isEmpty()) {
                return;
            }
            android.app.ApplicationExitInfo last = exits.get(0);
            android.content.SharedPreferences seen = context.getSharedPreferences(CRASH, Context.MODE_PRIVATE);
            boolean ours = last.getReason() == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE
                    || last.getReason() == android.app.ApplicationExitInfo.REASON_ANR;
            if (ours && last.getTimestamp() > seen.getLong("vu", 0)) {
                seen.edit().putLong("vu", last.getTimestamp()).apply();
                add("PLANTAGE " + (last.getReason() == android.app.ApplicationExitInfo.REASON_ANR
                        ? "application bloquée" : "code natif") + " : " + last.getDescription());
                mark();
            }
        } catch (RuntimeException ignored) {
            // Asking must never stop the app from starting
        }
    }

    private static synchronized void mark() {
        if (file != null) {
            try {
                new File(file.getParentFile(), CRASH).createNewFile();
            } catch (IOException ignored) {
                // No question next time, the log still holds the crash
            }
        }
    }

    /** What is safe to hand to a stranger: no address, no PC name, no key. */
    static String scrub(String text, java.util.List<String> names) {
        for (String name : names) {
            if (name != null && name.length() > 1) {
                text = text.replace(name, "<PC>");
            }
        }
        return text
                .replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "<e-mail>")
                .replaceAll("\\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b", "<mac>")
                .replaceAll("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b", "<ip>")
                // At least three colons or "::": the time of each line stays
                .replaceAll("(?<![\\w:])(?:[0-9A-Fa-f]{1,4}:){3,7}[0-9A-Fa-f]{1,4}", "<ip>")
                .replaceAll("(?<![\\w:])(?:[0-9A-Fa-f]{1,4}:)+:(?:[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4})*)?", "<ip>")
                .replaceAll("\\b[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\\b", "<id>")
                // Host names; a class name such as java.io.File goes on after the ending
                .replaceAll("\\b[\\w-]+(?:\\.[\\w-]+)*\\.(?:fr|com|net|org|io|me|local|lan|ovh|dev|eu|de|es|it)(?![\\w.(])", "<adresse>")
                .replaceAll("[A-Za-z0-9+/=_-]{32,}", "<clé>");
    }

    /** The log with what the device is, ready to be shared. */
    public static String report(Context context) {
        java.util.List<String> names = new java.util.ArrayList<>();
        try {
            com.limelight.computers.ComputerDatabaseManager database =
                    new com.limelight.computers.ComputerDatabaseManager(context);
            for (com.limelight.nvstream.http.ComputerDetails computer : database.getAllComputers()) {
                names.add(computer.name);
            }
            database.close();
        } catch (RuntimeException ignored) {
            // No list of PCs: the addresses are still removed
        }
        return "Diana " + com.limelight.BuildConfig.VERSION_NAME + " (" + com.limelight.BuildConfig.VERSION_CODE + ")\n"
                + "Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")\n"
                + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + ", "
                + android.os.Build.SUPPORTED_ABIS[0] + "\n\n"
                + scrub(read(MAX_BYTES), names);
    }

    /** Opens the device's own share menu: nothing leaves without the user picking where. */
    public static void share(android.app.Activity activity) {
        String report = report(activity);
        android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain");
        try {
            File copy = new File(activity.getCacheDir(), "diana-journal.txt");
            try (FileOutputStream out = new FileOutputStream(copy)) {
                out.write(report.getBytes(StandardCharsets.UTF_8));
            }
            android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(activity,
                    activity.getPackageName() + ".fileprovider", copy);
            send.putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri("Diana", uri));
        } catch (IOException | IllegalArgumentException e) {
            // Without a file, the end of it as text
            send.putExtra(android.content.Intent.EXTRA_TEXT,
                    report.substring(Math.max(0, report.length() - 20_000)));
        }
        activity.startActivity(android.content.Intent.createChooser(send, "Diana"));
    }

    /** After a crash: offers the log, once answered it is not asked again. */
    public static void offer(android.app.Activity activity) {
        if (file == null) {
            return;
        }
        File marker = new File(file.getParentFile(), CRASH);
        if (!marker.exists()) {
            return;
        }
        com.limelight.ui.Keys.on(new android.app.AlertDialog.Builder(activity)
                .setTitle(com.limelight.R.string.crash_title)
                .setMessage(com.limelight.R.string.crash_message)
                .setPositiveButton(com.limelight.R.string.journal_share, (d, w) -> {
                    marker.delete();
                    share(activity);
                })
                .setNegativeButton(com.limelight.R.string.crash_no, (d, w) -> marker.delete())
                .setOnCancelListener(d -> marker.delete())
                .show());
    }

    public static synchronized void add(String message) {
        if (file == null) {
            return;
        }
        String line = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date()) + " " + message + "\n";
        try {
            if (file.length() > MAX_BYTES) {
                String recent = read(MAX_BYTES / 2);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(recent.getBytes(StandardCharsets.UTF_8));
                }
            }
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // The log must never break the app
        }
    }

    /** The end of the log, at most that many bytes. */
    public static synchronized String read(int bytes) {
        if (file == null || !file.isFile()) {
            return "";
        }
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] data = new byte[(int) Math.min(bytes, in.length())];
            in.seek(in.length() - data.length);
            in.readFully(data);
            return new String(data, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    public static synchronized void clear() {
        if (file != null) {
            file.delete();
        }
    }

    private Journal() {}
}
