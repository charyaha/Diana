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
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
        add("---- Diana " + com.limelight.BuildConfig.VERSION_NAME + " ----");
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
