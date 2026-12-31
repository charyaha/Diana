package com.limelight.utils;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.InputDevice;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.binding.input.BuiltinGamepad;

/**
 * Runs in the background whatever application is in front: switches the console's controls off
 * while another gamepad is connected, and switches the gamepads off once the console has slept
 * for the chosen time.
 */
public class PadService extends Service implements InputManager.InputDeviceListener {
    private static final String SLEEP_OFF = "com.limelight.PAD_SLEEP_OFF";

    private final Handler handler = new Handler(Looper.getMainLooper());
    // Delayed: switching the console's controls makes the system list the pads anew
    private final Runnable alone = () -> {
        if (!ConsolePad.wanted(this)) {
            ConsolePad.restore(this);
        }
    };
    private final DisplayManager.DisplayListener television = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int displayId) {
            evaluate();
        }
        @Override public void onDisplayRemoved(int displayId) {
            evaluate();
        }
        @Override public void onDisplayChanged(int displayId) {}
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                schedule();
            } else {
                ((AlarmManager) getSystemService(ALARM_SERVICE)).cancel(alarm());
                evaluate();
            }
        }
    };

    /** Starts or stops the service, as the two settings ask. */
    public static void update(Context context) {
        Intent intent = new Intent(context, PadService.class);
        try {
            if (ConsolePad.available()
                    && (ConsolePad.enabled(context) || ConsolePad.sleepMinutes(context) > 0)) {
                if (Build.VERSION.SDK_INT >= 26) {
                    context.startForegroundService(intent);
                } else {
                    context.startService(intent);
                }
            } else {
                context.stopService(intent);
                ConsolePad.restore(context);
            }
        } catch (Exception e) {
            Journal.add("Service manettes : pas démarré, " + e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                    new NotificationChannel("pads", getString(R.string.tab_pads), NotificationManager.IMPORTANCE_MIN));
            builder = new Notification.Builder(this, "pads");
        } else {
            builder = new Notification.Builder(this);
        }
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_gamepad)
                .setContentTitle(getString(R.string.pads_watching))
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, PcView.class), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(42, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(42, notification);
        }
        ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this, handler);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(television, handler);
        registerReceiver(screen, filter);
        Journal.add("Service manettes : démarré");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && SLEEP_OFF.equals(intent.getAction())) {
            switchPadsOff();
        } else {
            evaluate();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
        unregisterReceiver(screen);
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(television);
        ((AlarmManager) getSystemService(ALARM_SERVICE)).cancel(alarm());
        handler.removeCallbacks(alone);
        super.onDestroy();
    }

    private void evaluate() {
        BuiltinGamepad.load(this);
        handler.removeCallbacks(alone);
        note();
        if (ConsolePad.wanted(this)) {
            ConsolePad.cut(this);
        } else {
            handler.postDelayed(alone, 2000);
        }
    }

    private String seen = "";

    private void note() {
        StringBuilder pads = new StringBuilder();
        for (InputDevice pad : BuiltinGamepad.connected()) {
            pads.append(String.format(" [%d %s %04x:%04x]", pad.getId(), pad.getName(),
                    pad.getVendorId(), pad.getProductId()));
        }
        if (!seen.equals(pads.toString())) {
            seen = pads.toString();
            Journal.add("Service manettes, présentes :" + seen);
        }
    }

    private PendingIntent alarm() {
        Intent intent = new Intent(this, PadService.class).setAction(SLEEP_OFF);
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        return Build.VERSION.SDK_INT >= 26
                ? PendingIntent.getForegroundService(this, 1, intent, flags)
                : PendingIntent.getService(this, 1, intent, flags);
    }

    private void schedule() {
        BuiltinGamepad.load(this);
        int minutes = ConsolePad.sleepMinutes(this);
        if (minutes == 0 || !BuiltinGamepad.hasExternalGamepad()) {
            return;
        }
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        long when = SystemClock.elapsedRealtime() + minutes * 60000L;
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, when, alarm());
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, when, alarm());
        }
        Journal.add("Veille : manettes éteintes dans " + minutes + " min");
    }

    private void switchPadsOff() {
        BuiltinGamepad.load(this);
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power.isInteractive() || ConsolePad.sleepMinutes(this) == 0
                || !BuiltinGamepad.hasExternalGamepad()) {
            return;
        }
        // The console must stay awake until Bluetooth is back on
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "diana:pads").acquire(20000);
        ConsolePad.switchPadsOff();
    }

    @Override public void onInputDeviceAdded(int deviceId) {
        evaluate();
        // A pad switched on while the console already sleeps gets its countdown too
        if (!((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()) {
            schedule();
        }
    }
    @Override public void onInputDeviceRemoved(int deviceId) { evaluate(); }
    @Override public void onInputDeviceChanged(int deviceId) {}

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
