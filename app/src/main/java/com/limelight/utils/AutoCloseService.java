package com.limelight.utils;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.preference.PreferenceManager;

import com.limelight.Game;
import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

/**
 * Closes the game that was left running on the PC, some minutes after the stream was left.
 * Coming back to a game of that PC calls it off, and so does the button of the notification.
 */
public class AutoCloseService extends Service {
    public static final String PREF = "auto_close_minutes";
    static final String START = "com.limelight.AUTO_CLOSE_START";
    static final String KEEP = "com.limelight.AUTO_CLOSE_KEEP";
    static final String CLOSE = "com.limelight.AUTO_CLOSE_NOW";
    private static final int RUNNING = 43, SOON = 44;

    /** Where the PC is talked to, away from the main thread. */
    public static java.util.concurrent.Executor worker = task -> new Thread(task).start();
    /** The game being counted down, one at a time: the last one left. */
    private static Intent pending;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable soon = this::warn;
    private final Runnable due = this::close;
    private PowerManager.WakeLock awake;

    public static int minutes(Context context) {
        try {
            return Integer.parseInt(PreferenceManager.getDefaultSharedPreferences(context).getString(PREF, "5"));
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    /** The stream of this game screen was left without closing the game. */
    public static void left(Context context, Intent stream) {
        if (minutes(context) <= 0 || stream.getStringExtra(Game.EXTRA_HOST) == null) {
            return;
        }
        start(context, new Intent(context, AutoCloseService.class).setAction(START).putExtras(stream));
    }

    /** A stream starts or the game was closed: nothing left to do for this PC. */
    public static void forget(Context context, String pcUuid) {
        if (pending != null && (pcUuid == null || pcUuid.equals(pending.getStringExtra(Game.EXTRA_PC_UUID)))) {
            pending = null;
            context.stopService(new Intent(context, AutoCloseService.class));
        }
    }

    private static void start(Context context, Intent intent) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Journal.add("Fermeture automatique : pas démarrée, " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (START.equals(action)) {
            cancelTimers();
            pending = intent;
            long delay = minutes(this) * 60000L;
            show(RUNNING, delay);
            hold(delay + 120000);
            handler.postDelayed(soon, Math.max(0, delay - 60000));
            handler.postDelayed(due, delay);
            // The safety net, should the console doze off in spite of the lock
            alarm(delay + 5000);
            Journal.add("Fermeture automatique dans " + delay / 60000 + " min");
        } else {
            // Every start has to put a notification up, whatever it asks
            show(RUNNING, 0);
            if (CLOSE.equals(action) && pending != null) {
                close();
            } else {
                if (KEEP.equals(action)) {
                    Journal.add("Fermeture automatique : jeu gardé");
                    pending = null;
                }
                if (pending == null) {
                    stopSelf();
                }
            }
        }
        return START_NOT_STICKY;
    }

    private void warn() {
        if (pending != null) {
            show(SOON, 60000);
        }
    }

    private void close() {
        Intent game = pending;
        cancelTimers();
        if (game == null) {
            stopSelf();
            return;
        }
        pending = null;
        hold(90000);
        Context context = getApplicationContext();
        worker.execute(() -> {
            quit(context, game);
            handler.post(() -> {
                // Another game may have been left in the meantime
                if (pending == null) {
                    stopSelf();
                }
            });
        });
    }

    /** Blocking. Closes the game if it is still the one running, through the PC's VPN if need be. */
    static boolean quit(Context context, Intent game) {
        if (attempt(context, game)) {
            return true;
        }
        String uuid = game.getStringExtra(Game.EXTRA_PC_UUID);
        String vpn = uuid == null ? null : StreamMode.vpnNameFor(context, uuid);
        if (vpn == null || vpn.isEmpty()) {
            return false;
        }
        // The application waits here too before touching the tunnel
        synchronized (AutoConnect.class) {
            if (Vpn.anyActive(context)
                    || !Vpn.TAILSCALE.equals(vpn) && Vpn.consent(context) != null) {
                return false;
            }
            try {
                Vpn.up(context, vpn);
            } catch (Exception e) {
                Journal.add("Fermeture automatique : VPN impossible, " + e);
                return false;
            }
            try {
                for (int i = 0; i < 3; i++) {
                    Thread.sleep(2000);
                    if (attempt(context, game)) {
                        return true;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                try {
                    Vpn.down(context);
                } catch (Exception e) {
                    Journal.add("Fermeture automatique : VPN resté allumé, " + e);
                }
            }
        }
        return false;
    }

    /** True once the PC has answered: closed, or nothing of ours left to close. */
    private static boolean attempt(Context context, Intent game) {
        try {
            byte[] der = game.getByteArrayExtra(Game.EXTRA_SERVER_CERT);
            X509Certificate cert = der == null ? null : (X509Certificate) CertificateFactory
                    .getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
            NvHTTP http = new NvHTTP(new ComputerDetails.AddressTuple(game.getStringExtra(Game.EXTRA_HOST),
                    game.getIntExtra(Game.EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT)),
                    game.getIntExtra(Game.EXTRA_HTTPS_PORT, 0), game.getStringExtra(Game.EXTRA_UNIQUEID),
                    cert, PlatformBinding.getCryptoProvider(context));
            if (http.getCurrentGame(http.getServerInfo(true)) != game.getIntExtra(Game.EXTRA_APP_ID, -1)) {
                Journal.add("Fermeture automatique : le jeu ne tourne plus");
                return true;
            }
            boolean closed = http.quitApp();
            Journal.add("Fermeture automatique : " + (closed ? "jeu fermé" : "refusée par le PC"));
            return true;
        } catch (Exception e) {
            Journal.add("Fermeture automatique : PC pas joint, " + e);
            return false;
        }
    }

    private PendingIntent order(String action) {
        Intent intent = new Intent(this, AutoCloseService.class).setAction(action);
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        return Build.VERSION.SDK_INT >= 26
                ? PendingIntent.getForegroundService(this, 2, intent, flags)
                : PendingIntent.getService(this, 2, intent, flags);
    }

    private void alarm(long delay) {
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        long when = SystemClock.elapsedRealtime() + delay;
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, when, order(CLOSE));
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, when, order(CLOSE));
        }
    }

    private void hold(long millis) {
        release();
        awake = ((PowerManager) getSystemService(POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "diana:autoclose");
        awake.acquire(millis);
    }

    private void release() {
        if (awake != null && awake.isHeld()) {
            awake.release();
        }
    }

    private void cancelTimers() {
        handler.removeCallbacks(soon);
        handler.removeCallbacks(due);
        ((AlarmManager) getSystemService(ALARM_SERVICE)).cancel(order(CLOSE));
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(SOON);
    }

    /** The countdown, then a louder one for the last minute. */
    private void show(int id, long left) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            String channel = id == SOON ? "autoclose_soon" : "autoclose";
            manager.createNotificationChannel(new NotificationChannel(channel,
                    getString(R.string.autoclose_title),
                    id == SOON ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW));
            builder = new Notification.Builder(this, channel);
        } else {
            builder = new Notification.Builder(this);
        }
        String name = pending == null ? null : pending.getStringExtra(Game.EXTRA_APP_NAME);
        builder.setSmallIcon(R.drawable.ic_gamepad)
                .setContentTitle(getString(id == SOON ? R.string.autoclose_soon : R.string.autoclose_title))
                .setContentText(name == null ? "" : name)
                .setOnlyAlertOnce(true)
                .setOngoing(true);
        if (left > 0) {
            builder.setWhen(System.currentTimeMillis() + left).setShowWhen(true).setUsesChronometer(true)
                    .addAction(new Notification.Action.Builder(null,
                            getString(R.string.autoclose_keep), order(KEEP)).build());
            if (Build.VERSION.SDK_INT >= 24) {
                builder.setChronometerCountDown(true);
            }
        }
        if (id == SOON) {
            manager.notify(SOON, builder.build());
        } else if (Build.VERSION.SDK_INT >= 34) {
            startForeground(RUNNING, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(RUNNING, builder.build());
        }
    }

    @Override
    public void onDestroy() {
        cancelTimers();
        release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
