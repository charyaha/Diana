package com.limelight.utils;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Only there to hear that the app was swiped away, the tunnel has to be cut right then. */
public class VpnGuardService extends Service {
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        AutoConnect.disconnectIfOurs(getApplicationContext());
        stopSelf();
    }
}
