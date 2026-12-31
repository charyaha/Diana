package com.limelight.utils;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.limelight.LimeLog;
import android.preference.PreferenceManager;
import java.util.List;
import java.io.InputStream;
import org.xmlpull.v1.XmlPullParserException;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.NvApp;
import com.limelight.computers.IdentityManager;
import com.limelight.binding.PlatformBinding;
import com.limelight.R;
import android.widget.Toast;
import android.os.Looper;
import android.os.Handler;
import com.limelight.nvstream.http.ComputerDetails;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;

/** Picks the local or remote profile and drives the WireGuard tunnel of the remote one. */
public final class AutoConnect {
    public static final String KEY_TYPE = "profile_connection_type";
    public static final String KEY_AUTO_BITRATE = "profile_auto_bitrate";
    public static final String KEY_APP_TUNNELS = "app_vpn_tunnels";
    public static final String KEY_VPN_AUTO = "app_vpn_auto";
    public static final String TYPE_LOCAL = "local";
    public static final String TYPE_REMOTE = "remote";



    // Bitrate picked by the last speed test, 0 when the profile's own one applies
    private static volatile int autoBitrate;

    public static int autoBitrate() {
        return autoBitrate;
    }

    private static final int SPEED_TEST_LIMIT_MS = 15000;

    private static volatile int lastMeasured;

    public static int lastMeasured() {
        return lastMeasured;
    }

    /** True when the launch is going to include a speed test. */
    public static boolean willMeasure(Context context) {
        return (StreamMode.isHomeSide(context) ? StreamMode.homeRate(context) : StreamMode.awayRate(context)) == 0;
    }

    /** Blocking. Runs the speed test if the active profile asks for it; the PC must be online. */
    public static synchronized void measureIfAsked(Context context, ComputerDetails computer) {
        autoBitrate = 0;
        if (!willMeasure(context) || computer.activeAddress == null) {
            return;
        }

        Journal.add("Speed test : début vers " + computer.activeAddress);
        final long started = System.currentTimeMillis();
        final int limit = StreamMode.isHomeSide(context) ? StreamMode.HOME_MAX : StreamMode.AWAY_MAX;
        final int[] measured = {0};
        // The test must never hold the game back: past the limit, the profile bitrate is used
        Thread test = new Thread(() -> {
            try {
                measured[0] = SpeedTest.measure(coverDownload(context, computer));
                Journal.add("Speed test : " + measured[0] / 1000f + " Mbit/s, " + SpeedTest.lastFiles
                        + " fichiers");
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: speed test failed: " + e);
            }
        });
        test.setDaemon(true);
        test.start();
        try {
            test.join(SPEED_TEST_LIMIT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        String message;
        if (!test.isAlive() && measured[0] > 0) {
            lastMeasured = measured[0];
            autoBitrate = SpeedTest.choose(measured[0], StreamMode.autoShare(context), limit);
            message = context.getString(R.string.auto_bitrate_result,
                    autoBitrate / 1000f, measured[0] / 1000f, coverBytes / 1024);
        } else {
            message = context.getString(R.string.auto_bitrate_failed);
        }

        Journal.add(message + " [" + (System.currentTimeMillis() - started) + " ms]");
        // The result is on the launch screen; only a failure is worth a bubble
        if (autoBitrate == 0) {
            final String text = message;
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
        }
    }

    // A tunnel that has just started needs a moment before the PC can be reached through it
    private static boolean waitForPc(ComputerDetails computer, int limitMs) {
        // WireGuard leads to the home address, Tailscale to the one typed by hand
        java.util.List<ComputerDetails.AddressTuple> addresses = new java.util.ArrayList<>();
        if (computer.localAddress != null) {
            addresses.add(computer.localAddress);
        }
        if (computer.manualAddress != null && !computer.manualAddress.equals(computer.localAddress)) {
            addresses.add(computer.manualAddress);
        }
        if (addresses.isEmpty()) {
            return true;
        }
        long end = System.currentTimeMillis() + limitMs;
        while (System.currentTimeMillis() < end) {
            for (ComputerDetails.AddressTuple address : addresses) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(address.address, address.port), 1000);
                    Journal.add("PC joignable par le VPN");
                    return true;
                } catch (IOException e) {
                    sleep(150);
                }
            }
        }
        Journal.add("PC injoignable par le VPN");
        return false;
    }

    // Shown with the result: small covers make the test read low
    private static volatile long coverBytes;

    // The test downloads the largest game cover from the PC, so nothing has to be installed there
    private static SpeedTest.Source coverDownload(Context context, ComputerDetails computer)
            throws IOException, XmlPullParserException {
        String uniqueId = new IdentityManager(context).getUniqueId();
        // A cover already on the device saves the list and eight downloads over a slow link
        NvApp largest = null;
        long largestSize = 0;
        File[] cached = CacheHelper.openPath(false, context.getCacheDir(), "boxart", computer.uuid).listFiles();
        if (cached != null) {
            for (File file : cached) {
                String name = file.getName();
                if (file.length() > largestSize && name.matches("\\d{1,10}\\.png")) {
                    NvApp app = new NvApp();
                    app.setAppId(name.substring(0, name.length() - 4));
                    largest = app;
                    largestSize = file.length();
                }
            }
        }

        NvHTTP http = new NvHTTP(computer.activeAddress, computer.httpsPort, uniqueId,
                computer.serverCert, PlatformBinding.getCryptoProvider(context));
        if (largest == null) {
            List<NvApp> apps = http.getAppList();
            // A few covers are enough, this delays the launch
            for (NvApp app : apps.subList(0, Math.min(8, apps.size()))) {
                long size = 0;
                try (InputStream in = http.getBoxArt(app)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) >= 0) {
                        size += n;
                    }
                }
                if (size > largestSize) {
                    largest = app;
                    largestSize = size;
                }
            }
            if (largest == null) {
                throw new IOException("No cover to download");
            }
        }
        coverBytes = largestSize;
        final NvApp cover = largest;
        return () -> http.getBoxArt(cover);
    }

    /** Home or away is now checked before every launch. */
    public static boolean isConfigured(Context context) {
        return true;
    }

    /**
     * Blocking, never call from the UI thread.
     * @return true if the tunnel was just requested, so the PC has to be polled again
     */
    public static synchronized boolean prepare(Context context, ComputerDetails computer) {
        autoBitrate = 0;
        StreamMode.setPc(context, computer.uuid);

        boolean home = isHome(context, computer);
        boolean connected = Vpn.isUp(context);
        if (home && connected) {
            // Back home: the tunnel is of no use any more
            try {
                Vpn.down(context);
                context.stopService(new Intent(context, VpnGuardService.class));
                connected = false;
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: cannot stop VPN: " + e);
            }
        }
        // Each PC has its own VPN, or none
        String vpn = StreamMode.vpnName(context);
        if (connected && !java.util.Objects.equals(vpn, Vpn.upName(context))) {
            try {
                Vpn.down(context);
                connected = false;
                sleep(1000);
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: cannot change VPN: " + e);
            }
        }
        // A tunnel can stay up without carrying anything: start it again
        if (connected && !waitForPc(computer, 4000)) {
            Journal.add("VPN actif mais muet, redémarrage");
            try {
                Vpn.down(context);
                connected = false;
                sleep(1500);
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: cannot restart VPN: " + e);
            }
        }
        StreamMode.setDetected(context, home);
        Journal.add("Réseau : " + (home ? "maison" : connected ? "dehors, VPN déjà actif" : "dehors")
                + ", réglage " + StreamMode.summary(context));
        if (home || connected || vpn == null || isVpnActive(context)) {
            return false;
        }
        if (!Vpn.TAILSCALE.equals(vpn) && Vpn.consent(context) != null) {
            toast(context, R.string.vpn_no_permission);
            return false;
        }

        try {
            Vpn.up(context, vpn);
            Journal.add("VPN allumé");
        } catch (Exception e) {
            LimeLog.warning("AutoConnect: VPN failed: " + e);
            toast(context, !Vpn.TAILSCALE.equals(vpn) ? R.string.vpn_did_not_start
                    : Vpn.tailscaleInstalled(context) ? R.string.tailscale_failed : R.string.tailscale_missing);
            return false;
        }
        try {
            context.startService(new Intent(context, VpnGuardService.class));
        } catch (IllegalStateException e) {
            LimeLog.warning("AutoConnect: guard not started: " + e);
        }
        if (!waitForPc(computer, 6000)) {
            Journal.add("VPN muet après démarrage, second essai");
            try {
                Vpn.down(context);
                sleep(1500);
                Vpn.up(context, vpn);
                context.startService(new Intent(context, VpnGuardService.class));
                waitForPc(computer, 8000);
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: VPN second try failed: " + e);
            }
        }
        return true;
    }

    /** Blocking. Picks the side as soon as the application opens. */
    public static void prepareAtLaunch(Context context, List<ComputerDetails> computers) {
        if (!isConfigured(context)) {
            return;
        }

        // A paired PC if there is one, else any known PC: it only tells home from away
        ComputerDetails target = null;
        String favorite = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(StreamMode.KEY_FAVORITE_PC, "");
        for (ComputerDetails computer : computers) {
            if (computer.localAddress == null) {
                continue;
            }
            if (favorite.equals(computer.uuid)) {
                target = computer;
                break;
            }
            if (target == null || (computer.serverCert != null && target.serverCert == null)) {
                target = computer;
            }
            if (computer.serverCert != null && isHome(context, computer)) {
                target = computer;
                break;
            }
        }
        // Away from home, only the favorite starts its VPN on its own; another PC waits to be tapped
        if (target != null && (favorite.equals(target.uuid) || isHome(context, target))) {
            prepare(context, target);
        }
    }

    /** Stops the built-in tunnel, a VPN started by another app is left alone. */
    public static void disconnectIfOurs(Context context) {
        if (!Vpn.isUp(context)) {
            return;
        }
        // Network work is not allowed on the main thread, but the process may be about to end
        Thread thread = new Thread(() -> {
            try {
                Vpn.down(context);
                Journal.add("VPN coupé");
                context.stopService(new Intent(context, VpnGuardService.class));
                toast(context, R.string.vpn_stopped);
            } catch (Exception e) {
                LimeLog.warning("AutoConnect: cannot stop VPN: " + e);
            }
        });
        thread.start();
        try {
            thread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void toast(Context context, int text) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }




    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isVpnActive(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return true;
            }
        }
        return false;
    }

    // Home means the local address answers over Wi-Fi or Ethernet itself, not through a VPN
    public static boolean isHome(Context context, ComputerDetails computer) {
        ComputerDetails.AddressTuple local = computer.localAddress;
        if (local == null) {
            return false;
        }

        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                    !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
                continue;
            }
            if (sameSubnet(cm.getLinkProperties(network), local.address)) {
                return true;
            }
            try (Socket socket = network.getSocketFactory().createSocket()) {
                socket.connect(new InetSocketAddress(local.address, local.port), 1500);
                return true;
            } catch (IOException e) {
                LimeLog.info("AutoConnect: PC not on this network: " + e.getMessage());
            }
        }
        return false;
    }

    private static boolean sameSubnet(LinkProperties link, String host) {
        if (link == null) {
            return false;
        }
        byte[] pc;
        try {
            pc = InetAddress.getByName(host).getAddress();
        } catch (IOException e) {
            return false;
        }
        for (LinkAddress own : link.getLinkAddresses()) {
            byte[] mine = own.getAddress().getAddress();
            // IPv4 home network only
            if (mine.length != 4 || pc.length != 4) {
                continue;
            }
            int bits = own.getPrefixLength();
            boolean same = bits >= 16;
            for (int i = 0; same && i < bits; i++) {
                int mask = 0x80 >> (i % 8);
                same = (mine[i / 8] & mask) == (pc[i / 8] & mask);
            }
            if (same) {
                return true;
            }
        }
        return false;
    }
}
