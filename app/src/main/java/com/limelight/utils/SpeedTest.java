package com.limelight.utils;

import java.io.IOException;
import java.io.InputStream;

/**
 * Measures the PC to device throughput by downloading the same file again and again, one at a time:
 * parallel downloads stall each other on the PC. Only the time spent receiving counts, not the
 * connection the PC closes after every file. Pure Java.
 */
public final class SpeedTest {
    private static final long DURATION_MS = 4000;

    public interface Source {
        InputStream open() throws IOException;
    }

    /** Whole files received by the last measure. */
    public static volatile int lastFiles;

    /** @return kbit/s */
    public static int measure(Source source) throws IOException {
        byte[] buffer = new byte[16384];
        long end = System.nanoTime() + DURATION_MS * 1_000_000L;
        long bytes = 0;
        long receiving = 0;
        int files = 0;
        int failures = 0;
        IOException error = null;

        while (System.nanoTime() < end && failures < 3) {
            try (InputStream in = source.open()) {
                long from = System.nanoTime();
                long size = 0;
                int n;
                // A very slow link must still give a figure
                while ((n = in.read(buffer)) >= 0) {
                    size += n;
                    if (System.nanoTime() >= end) {
                        break;
                    }
                }
                receiving += System.nanoTime() - from;
                bytes += size;
                if (n < 0) {
                    files++;
                }
            } catch (IOException e) {
                failures++;
                error = e;
            }
        }

        lastFiles = files;
        if (bytes == 0 || receiving <= 0) {
            throw new IOException("Nothing received " + (error == null ? "" : error));
        }
        return (int) (bytes * 8_000_000L / receiving);
    }

    /** The chosen share of the link, the rest being the margin; never above the limit. */
    public static int choose(int measuredKbps, int percent, int limitKbps) {
        int chosen = (int) ((long) measuredKbps * percent / 100) / 500 * 500;
        return Math.min(limitKbps, Math.max(1000, chosen));
    }

    private SpeedTest() {}
}
