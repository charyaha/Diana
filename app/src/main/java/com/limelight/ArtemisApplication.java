package com.limelight;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.limelight.profiles.ProfilesManager;
import com.limelight.utils.AutoConnect;

public class ArtemisApplication extends Application {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int startedActivities;
    // Delayed, so that switching screens or quitting the game on the PC is not cut short
    private final Runnable leftApp = () -> AutoConnect.disconnectIfOurs(this);
    @Override
    public void onCreate() {
        super.onCreate();
        com.limelight.utils.Journal.start(this);
        com.limelight.ui.Keys.followGamepad(this);
        forgetUnlockCode();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) {
                if (startedActivities++ == 0) {
                    com.limelight.utils.PadService.update(ArtemisApplication.this);
                    com.limelight.utils.ConsolePad.startStream(ArtemisApplication.this);
                }
                handler.removeCallbacks(leftApp);
            }
            @Override public void onActivityStopped(Activity activity) {
                if (--startedActivities == 0 && !activity.isChangingConfigurations()) {
                    // Left from the PC list: the favorite opens again next time
                    if (activity instanceof PcView) {
                        PcView.favoriteOpened = false;
                    }
                    handler.postDelayed(leftApp, 15000);
                }
            }
            @Override public void onActivityCreated(Activity activity, Bundle state) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
        ProfilesManager profilesManager = ProfilesManager.getInstance();
        if (!profilesManager.load(this)) {
            Toast.makeText(this, R.string.profile_manager_failed_to_load, Toast.LENGTH_LONG).show();
        } else {
            com.limelight.utils.StreamMode.migrateProfiles(this);
        }
    }

    // The console code an earlier beta could keep is erased
    private void forgetUnlockCode() {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(this).edit()
                .remove("unlock_code").remove("unlock_pads").remove("unlock_tried").apply();
        try {
            java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            store.deleteEntry("diana_unlock");
        } catch (Exception ignored) {
            // No key was ever made
        }
    }
}
