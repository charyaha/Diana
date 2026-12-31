package com.limelight.utils;

import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.BadConfigException;
import com.wireguard.config.Config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The built-in WireGuard, and Tailscale, whose own application is asked to connect. Configurations hold a private key: they stay in the app's private
 * storage and are left out of backups.
 */
public final class Vpn {
    private static final String DIR = "vpn";
    private static final String SUFFIX = ".conf";

    private static final Tunnel TUNNEL = new Tunnel() {
        @Override
        public String getName() {
            return "diana";
        }

        @Override
        public void onStateChange(State newState) {}
    };

    public static final String KEY_DEFAULT = "app_vpn_default";

    /** The entry of the list that stands for the Tailscale application. */
    public static final String TAILSCALE = "Tailscale";
    private static final String TAILSCALE_PACKAGE = "com.tailscale.ipn";
    // Kept on disk: unlike WireGuard, Tailscale stays connected if this application is killed
    private static final String KEY_TAILSCALE_STARTED = "tailscale_started";

    private static GoBackend backend;
    private static volatile String upName;

    /** The configuration the running tunnel was started with. */
    public static String upName(Context context) {
        return startedTailscale(context) ? TAILSCALE : upName;
    }

    private static synchronized GoBackend backend(Context context) {
        if (backend == null) {
            backend = new GoBackend(context.getApplicationContext());
        }
        return backend;
    }

    private static File file(Context context, String name) {
        return new File(new File(context.getFilesDir(), DIR), name.replace('/', ' ') + SUFFIX);
    }

    public static List<String> names(Context context) {
        List<String> names = new ArrayList<>();
        String[] files = new File(context.getFilesDir(), DIR).list();
        if (files != null) {
            for (String file : files) {
                if (file.endsWith(SUFFIX)) {
                    names.add(file.substring(0, file.length() - SUFFIX.length()));
                }
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Checks the file is a WireGuard configuration before keeping it. */
    public static void save(Context context, String name, InputStream in) throws IOException, BadConfigException {
        byte[] content = read(in);
        Config.parse(new ByteArrayInputStream(content));
        keep(context, name, content);
    }

    public static void addTailscale(Context context) throws IOException {
        keep(context, TAILSCALE, TAILSCALE.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean tailscaleInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo(TAILSCALE_PACKAGE, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Only a WireGuard entry needs Android's permission: asking for it would take it from Tailscale. */
    public static boolean hasWireGuard(Context context) {
        for (String name : names(context)) {
            if (!TAILSCALE.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static void keep(Context context, String name, byte[] content) throws IOException {
        File target = file(context, name);
        target.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(content);
        }
    }

    public static void delete(Context context, String name) {
        file(context, name).delete();
    }

    /** Null once the user has allowed the app to create a VPN, else the screen asking for it. */
    public static Intent consent(Context context) {
        return VpnService.prepare(context);
    }

    public static synchronized boolean isUp(Context context) {
        if (startedTailscale(context)) {
            if (anyVpn(context)) {
                return true;
            }
            // Switched off by hand since: it is not ours any more
            setStartedTailscale(context, false);
        }
        return backend != null && backend.getState(TUNNEL) == Tunnel.State.UP;
    }

    /** Blocking. Only this app goes through the tunnel. */
    public static void up(Context context, String name) throws Exception {
        if (TAILSCALE.equals(name)) {
            connectTailscale(context);
            return;
        }
        String content;
        try (InputStream in = new FileInputStream(file(context, name))) {
            content = new String(read(in), StandardCharsets.UTF_8);
        }
        Config config = Config.parse(new ByteArrayInputStream(
                onlyFor(content, context.getPackageName()).getBytes(StandardCharsets.UTF_8)));
        backend(context).setState(TUNNEL, Tunnel.State.UP, config);
        upName = name;
    }

    /** Blocking. */
    public static void down(Context context) throws Exception {
        if (startedTailscale(context)) {
            context.sendBroadcast(tailscaleOrder("DISCONNECT_VPN")
                    .setClassName(TAILSCALE_PACKAGE, TAILSCALE_PACKAGE + ".IPNReceiver"));
            setStartedTailscale(context, false);
            return;
        }
        backend(context).setState(TUNNEL, Tunnel.State.DOWN, null);
    }

    private static Intent tailscaleOrder(String order) {
        return new Intent(TAILSCALE_PACKAGE + "." + order).setPackage(TAILSCALE_PACKAGE);
    }

    private static void connectTailscale(Context context) throws Exception {
        if (!tailscaleInstalled(context)) {
            throw new IOException("Tailscale is not installed");
        }
        try {
            // Tailscale's invisible screen for automation: it also wakes the application up
            context.startActivity(tailscaleOrder("CONNECT_VPN")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (android.content.ActivityNotFoundException older) {
            context.sendBroadcast(tailscaleOrder("CONNECT_VPN")
                    .setClassName(TAILSCALE_PACKAGE, TAILSCALE_PACKAGE + ".IPNReceiver"));
        }
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
            if (anyVpn(context)) {
                setStartedTailscale(context, true);
                return;
            }
        }
        // Too late: it must not come up afterwards with nobody to switch it off
        context.sendBroadcast(tailscaleOrder("DISCONNECT_VPN")
                .setClassName(TAILSCALE_PACKAGE, TAILSCALE_PACKAGE + ".IPNReceiver"));
        throw new IOException("Tailscale did not connect");
    }

    /** Whether a VPN is on, ours or not. */
    public static boolean anyActive(Context context) {
        return anyVpn(context);
    }

    private static boolean anyVpn(Context context) {
        android.net.ConnectivityManager manager =
                (android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (android.net.Network network : manager.getAllNetworks()) {
            android.net.NetworkCapabilities can = manager.getNetworkCapabilities(network);
            if (can != null && can.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                return true;
            }
        }
        return false;
    }

    private static boolean startedTailscale(Context context) {
        return android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(KEY_TAILSCALE_STARTED, false);
    }

    private static void setStartedTailscale(Context context, boolean started) {
        android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putBoolean(KEY_TAILSCALE_STARTED, started).commit();
    }

    static String onlyFor(String content, String packageName) {
        StringBuilder result = new StringBuilder();
        for (String line : content.replace("\uFEFF", "").split("\r?\n")) {
            String lower = line.trim().toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("includedapplications") || lower.startsWith("excludedapplications")) {
                continue;
            }
            result.append(line).append('\n');
            if (lower.startsWith("[interface]")) {
                result.append("IncludedApplications = ").append(packageName).append('\n');
            }
        }
        return result.toString();
    }

    private static byte[] read(InputStream in) throws IOException {
        if (in == null) {
            throw new IOException("Unreadable file");
        }
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) >= 0) {
            bytes.write(buffer, 0, n);
            if (bytes.size() > 65536) {
                throw new IOException("Too large for a configuration");
            }
        }
        return bytes.toByteArray();
    }

    private Vpn() {}
}
