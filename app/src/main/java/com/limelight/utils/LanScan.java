package com.limelight.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;

import androidx.preference.PreferenceManager;

import com.limelight.nvstream.http.NvHTTP;
import com.wireguard.config.Config;
import com.wireguard.config.InetNetwork;
import com.wireguard.config.Peer;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Finds PCs by knocking on every address of the likely home networks. The usual announcement (mDNS) does not
 * cross a VPN and is lost by some routers, so it cannot be the only way.
 */
public final class LanScan {
    private static final String KEY_SEEN = "lan_scan_seen";
    private static final int MAX_NETWORKS = 6;

    private LanScan() {
    }

    /** "192.168.1" for a private IPv4 address, null for anything else (never scan public networks). */
    public static String prefix(String address) {
        if (address == null || !address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        String[] part = address.split("\\.");
        int a = Integer.parseInt(part[0]), b = Integer.parseInt(part[1]);
        boolean home = a == 10 || (a == 192 && b == 168) || (a == 172 && b >= 16 && b <= 31);
        return home ? address.substring(0, address.lastIndexOf('.')) : null;
    }

    /** Networks to search: this one, those of the PCs already known, those seen before, those of the VPN files. */
    public static List<String> networks(Context context, Collection<String> knownAddresses) {
        Set<String> all = new LinkedHashSet<>();
        Set<String> here = local(context);
        all.addAll(here);
        for (String address : knownAddresses) {
            String p = prefix(address);
            if (p != null) {
                all.add(p);
            }
        }
        List<String> seen = new ArrayList<>();
        for (String p : PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_SEEN, "").split(",")) {
            if (!p.isEmpty()) {
                seen.add(p);
            }
        }
        all.addAll(seen);
        all.addAll(ofVpnFiles(context));

        // Remember the networks of the console, most recent first, to find the PC again from elsewhere
        Set<String> keep = new LinkedHashSet<>(here);
        keep.addAll(seen);
        List<String> kept = new ArrayList<>(keep);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(KEY_SEEN, android.text.TextUtils.join(",", kept.subList(0, Math.min(4, kept.size())))).apply();

        List<String> result = new ArrayList<>(all);
        return result.subList(0, Math.min(MAX_NETWORKS, result.size()));
    }

    /** The Wi-Fi or cable networks the console is on, even while a VPN is up. */
    private static Set<String> local(Context context) {
        Set<String> found = new LinkedHashSet<>();
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities can = manager.getNetworkCapabilities(network);
                if (can == null || !(can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                        || can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    continue;
                }
                LinkProperties link = manager.getLinkProperties(network);
                if (link == null) {
                    continue;
                }
                for (LinkAddress address : link.getLinkAddresses()) {
                    InetAddress ip = address.getAddress();
                    String p = ip instanceof Inet4Address ? prefix(ip.getHostAddress()) : null;
                    if (p != null) {
                        found.add(p);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // No network information: the other sources remain
        }
        return found;
    }

    /** A WireGuard file that only routes the home network says where that network is. */
    private static Set<String> ofVpnFiles(Context context) {
        Set<String> found = new LinkedHashSet<>();
        File[] files = new File(context.getFilesDir(), "vpn").listFiles();
        if (files == null) {
            return found;
        }
        for (File file : files) {
            try (InputStream in = new FileInputStream(file)) {
                for (Peer peer : Config.parse(in).getPeers()) {
                    for (InetNetwork network : peer.getAllowedIps()) {
                        String p = network.getMask() >= 24 && network.getMask() < 32
                                ? prefix(network.getAddress().getHostAddress()) : null;
                        if (p != null) {
                            found.add(p);
                        }
                    }
                }
            } catch (Exception ignored) {
                // Tailscale marker or unreadable file
            }
        }
        return found;
    }

    /** True while any VPN carries the traffic. */
    public static boolean vpnUp(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities can = manager.getNetworkCapabilities(network);
                if (can != null && can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // No network information
        }
        return false;
    }

    /**
     * Through a VPN to a home never visited: its router is at the start or the end of a 192.168.x network.
     * Knocking on those 512 addresses tells which network it is.
     */
    public static List<String> routedNetworks(List<String> alreadySearched) throws InterruptedException {
        List<String> routers = new ArrayList<>();
        for (int n = 0; n < 256; n++) {
            if (!alreadySearched.contains("192.168." + n)) {
                routers.add("192.168." + n + ".254");
                routers.add("192.168." + n + ".1");
            }
        }
        Set<String> networks = new LinkedHashSet<>();
        for (int port : new int[] {80, 443}) {
            for (String router : answering(routers, port, true)) {
                networks.add(prefix(router));
            }
        }
        List<String> result = new ArrayList<>(networks);
        return result.subList(0, Math.min(MAX_NETWORKS, result.size()));
    }

    /** The addresses of these networks where a streaming server answers. Blocks for a few seconds. */
    public static List<String> search(List<String> networks, Set<String> skip) throws InterruptedException {
        return search(networks, skip, NvHTTP.DEFAULT_HTTP_PORT);
    }

    static List<String> search(List<String> networks, Set<String> skip, int port) throws InterruptedException {
        List<String> addresses = new ArrayList<>();
        for (String network : networks) {
            for (int host = 1; host < 255; host++) {
                if (!skip.contains(network + "." + host)) {
                    addresses.add(network + "." + host);
                }
            }
        }
        return answering(addresses, port, false);
    }

    /** With {@code refusalCounts}, a machine that says "nothing on this port" is there all the same. */
    private static List<String> answering(List<String> addresses, int port, boolean refusalCounts)
            throws InterruptedException {
        List<String> found = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(64);
        try {
            for (String address : addresses) {
                pool.execute(() -> {
                    try (Socket socket = new Socket()) {
                        // Long enough for a VPN over a mobile connection
                        socket.connect(new InetSocketAddress(address, port), 900);
                        found.add(address);
                    } catch (java.net.ConnectException e) {
                        if (refusalCounts && String.valueOf(e.getMessage()).contains("ECONNREFUSED")) {
                            found.add(address);
                        }
                    } catch (Exception ignored) {
                        // Nobody there
                    }
                });
            }
            pool.shutdown();
            pool.awaitTermination(40, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        return new ArrayList<>(found);
    }
}
