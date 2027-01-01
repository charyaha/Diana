package com.limelight;

import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.InputDevice;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.limelight.computers.ComputerManagerListener;
import com.limelight.computers.ComputerManagerService;
import com.limelight.grid.AppGridAdapter;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.profiles.ProfilesManager;
import com.limelight.utils.ArtPlanner;
import com.limelight.utils.LauncherFileSync;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.Dialog;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import android.app.Activity;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ContextMenu.ContextMenuInfo;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.AdapterView.AdapterContextMenuInfo;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import org.xmlpull.v1.XmlPullParserException;

public class AppView extends AppCompatActivity {
    private String computerName;
    private AppGridAdapter appGridAdapter;
    private String uuidString;
    private ShortcutHelper shortcutHelper;

    private ComputerDetails computer;
    private ComputerManagerService.ApplistPoller poller;
    private SpinnerDialog blockingLoadSpinner;
    private String lastRawApplist;
    private int lastRunningAppId;
    private boolean suspendGridUpdates;
    private boolean inForeground;
    private boolean showHiddenApps;
    private HashSet<Integer> hiddenAppIds = new HashSet<>();

    private PreferenceConfiguration prefConfig;

    private final static int START_OR_RESUME_ID = 1;
    private final static int QUIT_ID = 2;
    private final static int START_WITH_QUIT = 4;
    private final static int VIEW_DETAILS_ID = 5;
    private final static int CREATE_SHORTCUT_ID = 6;
    private final static int EXPORT_LAUNCHER_FILE_ID = 7;
    private final static int HIDE_APP_ID = 8;
    private final static int MOVE_APP_ID = 40;
    private final static int START_WITH_VDISPLAY = 20;
    private final static int START_WITH_QUIT_VDISPLAY = 21;

    public final static String HIDDEN_APPS_PREF_FILENAME = "HiddenApps";

    public final static String NAME_EXTRA = "Name";
    public final static String UUID_EXTRA = "UUID";
    public final static String NEW_PAIR_EXTRA = "NewPair";
    public final static String SHOW_HIDDEN_APPS_EXTRA = "ShowHiddenApps";

    private ComputerManagerService.ComputerManagerBinder managerBinder;
    private final ServiceConnection serviceConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName className, IBinder binder) {
            // Seen at opening: no search service to talk to, nothing to do rather than crash
            if (binder == null) {
                com.limelight.utils.Journal.add("Service de recherche absent à l'ouverture");
                return;
            }
            final ComputerManagerService.ComputerManagerBinder localBinder =
                    ((ComputerManagerService.ComputerManagerBinder)binder);

            // Wait in a separate thread to avoid stalling the UI
            new Thread() {
                @Override
                public void run() {
                    // Wait for the binder to be ready
                    localBinder.waitForReady();

                    // Get the computer object
                    computer = localBinder.getComputer(uuidString);
                    if (computer == null) {
                        finish();
                        return;
                    }

                    // Add a launcher shortcut for this PC (forced, since this is user interaction)
                    shortcutHelper.createAppViewShortcut(computer, true, getIntent().getBooleanExtra(NEW_PAIR_EXTRA, false));
                    shortcutHelper.reportComputerShortcutUsed(computer);

                    try {
                        appGridAdapter = new AppGridAdapter(AppView.this,
                                PreferenceConfiguration.readPreferences(AppView.this),
                                computer, localBinder.getUniqueId(),
                                showHiddenApps);
                    } catch (Exception e) {
                        e.printStackTrace();
                        finish();
                        return;
                    }

                    appGridAdapter.updateHiddenApps(hiddenAppIds, true);

                    // Now make the binder visible. We must do this after appGridAdapter
                    // is set to prevent us from reaching updateUiWithServerinfo() and
                    // touching the appGridAdapter prior to initialization.
                    managerBinder = localBinder;

                    // Load the app grid with cached data (if possible).
                    // This must be done _before_ startComputerUpdates()
                    // so the initial serverinfo response can update the running
                    // icon.
                    populateAppGridWithCache();

                    // Start updates
                    startComputerUpdates();

                    runOnUiThread(AppView.this::showRow);
                }
            }.start();
        }

        public void onServiceDisconnected(ComponentName className) {
            managerBinder = null;
        }
    };

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        this.prefConfig = PreferenceConfiguration.readPreferences(this);

        // If appGridAdapter is initialized, let it know about the configuration change.
        // If not, it will pick it up when it initializes.
        if (appGridAdapter != null) {
            // Update the app grid adapter to create grid items with the correct layout
            appGridAdapter.updateLayoutWithPreferences(this, this.prefConfig);

            showRow();
        }
    }

    // The tunnel is cut when the application is left: bring it back on return
    private volatile boolean reconnecting;

    private void reconnectVpn() {
        final ComputerManagerService.ComputerManagerBinder binder = managerBinder;
        ComputerDetails target = binder.getComputer(uuidString);
        if (target == null || reconnecting) {
            return;
        }
        reconnecting = true;
        new Thread(() -> {
            try {
                if (com.limelight.utils.AutoConnect.prepare(getApplicationContext(), target)) {
                    binder.invalidateStateForComputer(uuidString);
                }
            } finally {
                reconnecting = false;
                runOnUiThread(this::showMode);
            }
        }).start();
    }

    private void startComputerUpdates() {
        // Don't start polling if we're not bound or in the foreground
        if (managerBinder == null || !inForeground) {
            return;
        }

        reconnectVpn();

        managerBinder.startPolling(new ComputerManagerListener() {
            @Override
            public void notifyComputerUpdated(final ComputerDetails details) {
                // Do nothing if updates are suspended
                if (suspendGridUpdates) {
                    return;
                }

                // Don't care about other computers
                if (!details.uuid.equalsIgnoreCase(uuidString)) {
                    return;
                }

                if (details.state == ComputerDetails.State.OFFLINE) {
                    // Expected until the tunnel is back
                    if (reconnecting) {
                        return;
                    }

                    // The PC is unreachable now
                    AppView.this.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            // Display a toast to the user and quit the activity
                            Toast.makeText(AppView.this, R.string.lost_connection, Toast.LENGTH_SHORT).show();
                            startActivity(new Intent(AppView.this, PcView.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                            finish();
                        }
                    });

                    return;
                }

                // Close immediately if the PC is no longer paired
                if (details.state == ComputerDetails.State.ONLINE && details.pairState != PairingManager.PairState.PAIRED) {
                    AppView.this.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            // Disable shortcuts referencing this PC for now
                            shortcutHelper.disableComputerShortcut(details,
                                    getResources().getString(R.string.scut_not_paired));

                            // Display a toast to the user and quit the activity
                            Toast.makeText(AppView.this, R.string.scut_not_paired, Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    });

                    return;
                }

                // App list is the same or empty
                if (details.rawAppList == null || details.rawAppList.equals(lastRawApplist)) {

                    // Let's check if the running app ID changed
                    if (details.runningGameId != lastRunningAppId) {
                        // Update the currently running game using the app ID
                        lastRunningAppId = details.runningGameId;
                        updateUiWithServerinfo(details);
                    }

                    return;
                }

                lastRunningAppId = details.runningGameId;
                lastRawApplist = details.rawAppList;

                try {
                    updateUiWithAppList(NvHTTP.getAppListByReader(new StringReader(details.rawAppList)));
                    updateUiWithServerinfo(details);

                    if (blockingLoadSpinner != null) {
                        blockingLoadSpinner.dismiss();
                        blockingLoadSpinner = null;
                    }
                } catch (XmlPullParserException | IOException e) {
                    e.printStackTrace();
                }
            }
        });

        if (poller == null) {
            poller = managerBinder.createAppListPoller(computer);
        }
        poller.start();
    }

    private void stopComputerUpdates() {
        if (poller != null) {
            poller.stop();
        }

        if (managerBinder != null) {
            managerBinder.stopPolling();
        }

        if (appGridAdapter != null) {
            appGridAdapter.cancelQueuedOperations();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Assume we're in the foreground when created to avoid a race
        // between binding to CMS and onResume()
        inForeground = true;

        shortcutHelper = new ShortcutHelper(this);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_app_view);

        // Allow floating expanded PiP overlays while browsing apps
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setShouldDockBigOverlays(false);
        }

        UiHelper.notifyNewRootView(this);

        findViewById(R.id.settingsButton)
            .setOnClickListener(view -> startActivity(new Intent(this, com.limelight.preferences.StreamSettings.class)
                    .putExtra(com.limelight.preferences.StreamSettings.EXTRA_PC_SCREEN, true)));

        // Setup the profiles button
        findViewById(R.id.profilesButton)
            .setOnClickListener(v -> com.limelight.utils.PadMenu.show(this, this::showMode));

        findViewById(R.id.backButton).setOnClickListener(view -> {
            // The list is wanted: the favorite must not open again on the way
            PcView.favoriteOpened = true;
            startActivity(new Intent(this, PcView.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        findViewById(R.id.bluetoothButton).setOnClickListener(view -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
            } catch (android.content.ActivityNotFoundException ignored) {
                // No such screen on this device
            }
        });
        findViewById(R.id.updateButton).setOnClickListener(view -> com.limelight.utils.Updater.install(this));
        findViewById(R.id.tabGames).setOnClickListener(view -> chooseTab(false));
        findViewById(R.id.tabOthers).setOnClickListener(view -> chooseTab(true));

        showHiddenApps = getIntent().getBooleanExtra(SHOW_HIDDEN_APPS_EXTRA, false);
        uuidString = getIntent().getStringExtra(UUID_EXTRA);
        com.limelight.utils.StreamMode.setPc(this, uuidString);

        SharedPreferences hiddenAppsPrefs = getSharedPreferences(HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE);
        for (String hiddenAppIdStr : hiddenAppsPrefs.getStringSet(uuidString, new HashSet<String>())) {
            hiddenAppIds.add(Integer.parseInt(hiddenAppIdStr));
        }

        computerName = getIntent().getStringExtra(NAME_EXTRA);

        TextView label = findViewById(R.id.appListText);
        setTitle(computerName);
        label.setText(computerName);

        this.prefConfig = PreferenceConfiguration.readPreferences(this);

        // Bind to the computer manager service
        bindService(new Intent(this, ComputerManagerService.class), serviceConnection,
                Service.BIND_AUTO_CREATE);
    }

    private void updateHiddenApps(boolean hideImmediately) {
        HashSet<String> hiddenAppIdStringSet = new HashSet<>();

        for (Integer hiddenAppId : hiddenAppIds) {
            hiddenAppIdStringSet.add(hiddenAppId.toString());
        }

        getSharedPreferences(HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE)
                .edit()
                .putStringSet(uuidString, hiddenAppIdStringSet)
                .apply();

        appGridAdapter.updateHiddenApps(hiddenAppIds, hideImmediately);
    }

    private void populateAppGridWithCache() {
        try {
            // Try to load from cache
            lastRawApplist = CacheHelper.readInputStreamToString(CacheHelper.openCacheFileForInput(getCacheDir(), "applist", uuidString));
            List<NvApp> applist = NvHTTP.getAppListByReader(new StringReader(lastRawApplist));
            updateUiWithAppList(applist);
            LimeLog.info("Loaded applist from cache");
        } catch (IOException | XmlPullParserException e) {
            if (lastRawApplist != null) {
                LimeLog.warning("Saved applist corrupted: "+lastRawApplist);
                e.printStackTrace();
            }
            LimeLog.info("Loading applist from the network");
            // We'll need to load from the network
            loadAppsBlocking();
        }
    }

    private void loadAppsBlocking() {
        blockingLoadSpinner = SpinnerDialog.displayDialog(this, getResources().getString(R.string.applist_refresh_title),
                getResources().getString(R.string.applist_refresh_msg), true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        SpinnerDialog.closeDialogs(this);
        Dialog.closeDialogs();

        if (managerBinder != null) {
            unbindService(serviceConnection);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .registerInputDeviceListener(padListener, null);

        // Display a decoder crash notification if we've returned after a crash
        UiHelper.showDecoderCrashDialog(this);

        inForeground = true;
        startComputerUpdates();

        showMode();

        com.limelight.utils.Updater.lookFor(this, () -> {
            View update = findViewById(R.id.updateButton);
            if (update != null) {
                update.setVisibility(View.VISIBLE);
            }
        });
    }

    // Remember which gamepad is choosing the game: it will be player 1
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {
            com.limelight.binding.input.BuiltinGamepad.lead = event.getDeviceId();
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                chooseTab(code == KeyEvent.KEYCODE_BUTTON_R1);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        com.limelight.binding.input.BuiltinGamepad.lead = -1;
        return super.dispatchTouchEvent(event);
    }

    private void showTabs() {
        TextView games = findViewById(R.id.tabGames);
        TextView others = findViewById(R.id.tabOthers);
        if (games == null || others == null || appGridAdapter == null) {
            return;
        }
        boolean loaded = appGridAdapter.getFullCount() > 0;
        boolean onOthers = appGridAdapter.showingOthers();
        findViewById(R.id.tabs).setVisibility(loaded ? View.VISIBLE : View.GONE);
        games.setActivated(!onOthers);
        others.setActivated(onOthers);
        showEmpty(loaded && appGridAdapter.getCount() == 0);
    }

    /** An empty tab offers to bring entries over from the other one. */
    private void showEmpty(boolean empty) {
        android.view.ViewGroup root = findViewById(android.R.id.content);
        View add = root.findViewWithTag("addEntry");
        if (add == null) {
            if (!empty) {
                return;
            }
            android.widget.Button button = new android.widget.Button(this);
            button.setTag("addEntry");
            button.setText("+  " + getString(R.string.kind_add));
            button.setAllCaps(false);
            // The look of the chosen tab, white once the controller is on it
            button.setBackgroundResource(R.drawable.pill_tab);
            button.setTextColor(getResources().getColorStateList(R.color.pill_tab_text));
            button.setActivated(true);
            button.setStateListAnimator(null);
            button.setTextSize(16);
            float dp = getResources().getDisplayMetrics().density;
            button.setMinHeight(Math.round(44 * dp));
            button.setPadding(Math.round(28 * dp), 0, Math.round(28 * dp), 0);
            button.setFocusableInTouchMode(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                button.setDefaultFocusHighlightEnabled(false);
            }
            button.setOnClickListener(v -> chooseEntries());
            root.addView(button, new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER));
            add = button;
        }
        add.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            // Once the row has finished rebuilding, so that nothing takes it back
            add.post(add::requestFocus);
        }
    }

    private void chooseEntries() {
        boolean toOthers = appGridAdapter.showingOthers();
        List<NvApp> offered = new ArrayList<>();
        for (int i = 0; i < appGridAdapter.getFullCount(); i++) {
            AppObject app = appGridAdapter.getFull(i);
            if (!app.isHidden) {
                offered.add(app.app);
            }
        }
        String[] names = new String[offered.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = offered.get(i).getAppName();
        }
        boolean[] ticked = new boolean[names.length];
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.kind_add)
                .setMultiChoiceItems(names, ticked, (d, which, on) -> ticked[which] = on)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    List<NvApp> chosen = new ArrayList<>();
                    for (int i = 0; i < ticked.length; i++) {
                        if (ticked[i]) {
                            chosen.add(offered.get(i));
                        }
                    }
                    moveEntries(chosen, toOthers);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void moveEntries(List<NvApp> entries, boolean toOthers) {
        for (NvApp app : entries) {
            com.limelight.utils.AppKind.setOther(this, computer.uuid,
                    app.getAppUUID(), app.getAppName(), toOthers);
        }
        appGridAdapter.runningChanged();
        showTabs();
        List<NvApp> list = new ArrayList<>();
        for (int i = 0; i < appGridAdapter.getFullCount(); i++) {
            list.add(appGridAdapter.getFull(i).app);
        }
        syncLauncherFiles(list);
    }

    private void chooseTab(boolean others) {
        if (appGridAdapter != null) {
            appGridAdapter.showOthers(others);
            showTabs();
        }
    }

    private final android.hardware.input.InputManager.InputDeviceListener padListener =
            new android.hardware.input.InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int deviceId) { showMode(); }
                @Override public void onInputDeviceRemoved(int deviceId) { showMode(); }
                @Override public void onInputDeviceChanged(int deviceId) { showMode(); }
            };

    private void showMode() {
        ExtendedFloatingActionButton button = findViewById(R.id.profilesButton);
        // Missing on some devices
        if (button != null) {
            // Gamepad icon in the top right corner, with how many will play
            button.setIconResource(R.drawable.ic_gamepad);
            button.setText(getString(R.string.row_pads, com.limelight.utils.PadMenu.playing(this)));
            button.setVisibility(View.VISIBLE);
            button.extend();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .unregisterInputDeviceListener(padListener);

        inForeground = false;
        stopComputerUpdates();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == ShortcutHelper.REQUEST_CODE_EXPORT_ART_FILE) {
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                Uri uri = data.getData();
                ShortcutHelper.writeArtFileToUri(this, uri);
            } else {
                // Clear the content if the user cancelled or if there was an error before this point
                ShortcutHelper.artFileContentToExport = null;
                // Show "File export cancelled." toast only if the user explicitly cancelled.
                if (resultCode == Activity.RESULT_CANCELED) {
                    Toast.makeText(this, R.string.file_export_cancelled, Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);

        AdapterContextMenuInfo info = (AdapterContextMenuInfo) menuInfo;
        AppObject selectedApp = (AppObject) appGridAdapter.getItem(info.position);

        menu.setHeaderTitle(selectedApp.app.getAppName());

        // One way to start: the virtual display setting decides which screen, as for a plain tap
        if (lastRunningAppId != 0) {
            if (lastRunningAppId == selectedApp.app.getAppId()) {
                menu.add(Menu.NONE, START_OR_RESUME_ID, 1, getResources().getString(R.string.applist_menu_resume));
                menu.add(Menu.NONE, QUIT_ID, 2, getResources().getString(R.string.applist_menu_quit));
            } else {
                menu.add(Menu.NONE, prefConfig.useVirtualDisplay ? START_WITH_QUIT_VDISPLAY : START_WITH_QUIT,
                        1, getResources().getString(R.string.applist_menu_quit_and_start));
            }
        }

        boolean other = com.limelight.utils.AppKind.isOther(this, computer.uuid,
                selectedApp.app.getAppUUID(), selectedApp.app.getAppName());
        menu.add(Menu.NONE, MOVE_APP_ID, 3, getResources().getString(
                other ? R.string.move_to_games : R.string.move_to_others));

        // Kept only to bring back what was hidden before
        if (selectedApp.isHidden) {
            MenuItem hideAppItem = menu.add(Menu.NONE, HIDE_APP_ID, 3, getResources().getString(R.string.applist_menu_hide_app));
            hideAppItem.setCheckable(true);
            hideAppItem.setChecked(selectedApp.isHidden);
        }

        menu.add(Menu.NONE, VIEW_DETAILS_ID, 4, getResources().getString(R.string.applist_menu_details));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Only add an option to create shortcut if box art is loaded
            // and when we're in grid-mode (not list-mode).
            ImageView appImageView = info.targetView.findViewById(R.id.grid_image);
            if (appImageView != null) {
                // We have a grid ImageView, so we must be in grid-mode
                BitmapDrawable drawable = (BitmapDrawable)appImageView.getDrawable();
                if (drawable != null && drawable.getBitmap() != null) {
                    // We have a bitmap loaded too
                    menu.add(Menu.NONE, CREATE_SHORTCUT_ID, 5, getResources().getString(R.string.applist_menu_scut));
                }
            }
        }

        if (!other) {
            menu.add(Menu.NONE, EXPORT_LAUNCHER_FILE_ID, 6, getResources().getString(R.string.applist_menu_export_launcher));
        }
    }

    @Override
    public void onContextMenuClosed(Menu menu) {
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterContextMenuInfo info = (AdapterContextMenuInfo) item.getMenuInfo();
        final AppObject app = (AppObject) appGridAdapter.getItem(info.position);
        int itemId = item.getItemId();
        switch (itemId) {
            case START_WITH_QUIT:
            case START_WITH_QUIT_VDISPLAY: {
                boolean withVDiaplay = itemId == START_WITH_QUIT_VDISPLAY;
                if (withVDiaplay && !(computer.vDisplaySupported && computer.vDisplayDriverReady)) {
                    UiHelper.displayVdisplayConfirmationDialog(
                        AppView.this,
                        computer,
                        () -> UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                            @Override
                            public void run() {
                                ServerHelper.doStart(AppView.this, app.app, computer, managerBinder, true);
                            }
                        }, null),
                        null
                    );
                } else {
                    // Display a confirmation dialog first
                    UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                        @Override
                        public void run() {
                            ServerHelper.doStart(AppView.this, app.app, computer, managerBinder, withVDiaplay);
                        }
                    }, null);
                }
                return true;
            }

            case START_OR_RESUME_ID:
            case START_WITH_VDISPLAY: {
                boolean withVDiaplay = itemId == START_WITH_VDISPLAY;
                if (withVDiaplay && !(computer.vDisplaySupported && computer.vDisplayDriverReady)) {
                    UiHelper.displayVdisplayConfirmationDialog(
                            AppView.this,
                            computer,
                            () -> ServerHelper.doStart(AppView.this, app.app, computer, managerBinder, true),
                            null
                    );
                } else {
                    // Resume is the same as start for us
                    ServerHelper.doStart(AppView.this, app.app, computer, managerBinder, withVDiaplay);
                }
                return true;
            }

            case QUIT_ID: {
                // Display a confirmation dialog first
                UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                    @Override
                    public void run() {
                        suspendGridUpdates = true;
                        ServerHelper.doQuit(AppView.this, computer,
                                app.app, managerBinder, new Runnable() {
                                    @Override
                                    public void run() {
                                        // Trigger a poll immediately
                                        suspendGridUpdates = false;
                                        if (poller != null) {
                                            poller.pollNow();
                                        }
                                    }
                                });
                    }
                }, null);
                return true;
            }

            case VIEW_DETAILS_ID: {
                Dialog.displayDialog(AppView.this, getResources().getString(R.string.title_details), app.app.toString(), false);
                return true;
            }

            case HIDE_APP_ID: {
                if (item.isChecked()) {
                    // Transitioning hidden to shown
                    hiddenAppIds.remove(app.app.getAppId());
                } else {
                    // Transitioning shown to hidden
                    hiddenAppIds.add(app.app.getAppId());
                }
                updateHiddenApps(false);
                return true;
            }

            case MOVE_APP_ID: {
                boolean other = com.limelight.utils.AppKind.isOther(this, computer.uuid,
                        app.app.getAppUUID(), app.app.getAppName());
                moveEntries(java.util.Collections.singletonList(app.app), !other);
                return true;
            }

            case CREATE_SHORTCUT_ID: {
                ImageView appImageView = info.targetView.findViewById(R.id.grid_image);
                Bitmap appBits = ((BitmapDrawable) appImageView.getDrawable()).getBitmap();
                if (!shortcutHelper.createPinnedGameShortcut(computer, app.app, appBits)) {
                    Toast.makeText(AppView.this, getResources().getString(R.string.unable_to_pin_shortcut), Toast.LENGTH_LONG).show();
                }
                return true;
            }

            case EXPORT_LAUNCHER_FILE_ID: {
                if (app.app.getAppUUID() == null || (app.app.getAppUUID() != null && app.app.getAppUUID().isEmpty())) {
                    UiHelper.displayConfirmationDialog(
                            AppView.this,
                            getResources().getString(R.string.title_export_sunshine_launcher_file),
                            getResources().getString(R.string.message_export_sunshine_launcher_file),
                            getResources().getString(R.string.proceed),
                            getResources().getString(R.string.cancel),
                            () -> shortcutHelper.exportLauncherFile(computer, app.app),
                            null
                    );
                } else {
                    shortcutHelper.exportLauncherFile(computer, app.app);
                }
                return true;
            }

            default: {
                return super.onContextItemSelected(item);
            }
        }
    }

    private void updateUiWithServerinfo(final ComputerDetails details) {
        AppView.this.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                boolean updated = false;

                    // Look through our current app list to tag the running app
                for (int i = 0; i < appGridAdapter.getFullCount(); i++) {
                    AppObject existingApp = appGridAdapter.getFull(i);

                    // There can only be one or zero apps running.
                    if (existingApp.isRunning &&
                            existingApp.app.getAppId() == details.runningGameId) {
                        // This app was running and still is, so we're done now
                        return;
                    }
                    else if (existingApp.app.getAppId() == details.runningGameId) {
                        // This app wasn't running but now is
                        existingApp.isRunning = true;
                        updated = true;
                    }
                    else if (existingApp.isRunning) {
                        // This app was running but now isn't
                        existingApp.isRunning = false;
                        updated = true;
                    }
                    else {
                        // This app wasn't running and still isn't
                    }
                }

                if (updated) {
                    appGridAdapter.runningChanged();
                }
            }
        });
    }

    // Hidden apps get no launcher file
    private void syncLauncherFiles(List<NvApp> appList) {
        List<ArtPlanner.App> apps = new ArrayList<>();
        for (NvApp app : appList) {
            if (!hiddenAppIds.contains(app.getAppId())) {
                apps.add(new ArtPlanner.App(app.getAppUUID(), app.getAppName(),
                        com.limelight.utils.AppKind.isOther(this, computer.uuid,
                                app.getAppUUID(), app.getAppName())));
            }
        }
        LauncherFileSync.sync(this, computer.uuid, computer.name, apps);
    }

    private void updateUiWithAppList(final List<NvApp> appList) {
        AppView.this.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                syncLauncherFiles(appList);

                boolean updated = false;

                // First handle app updates and additions
                for (NvApp app : appList) {
                    boolean foundExistingApp = false;

                    // Try to update an existing app in the list first
                    for (int i = 0; i < appGridAdapter.getFullCount(); i++) {
                        AppObject existingApp = appGridAdapter.getFull(i);
                        if (existingApp.app.getAppId() == app.getAppId()) {
                            // Found the app; update its properties
                            if (!existingApp.app.getAppName().equals(app.getAppName())) {
                                existingApp.app.setAppName(app.getAppName());
                                updated = true;
                            }

                            foundExistingApp = true;
                            break;
                        }
                    }

                    if (!foundExistingApp) {
                        // This app must be new
                        appGridAdapter.addApp(new AppObject(app));

                        // We could have a leftover shortcut from last time this PC was paired
                        // or if this app was removed then added again. Enable those shortcuts
                        // again if present.
                        shortcutHelper.enableAppShortcut(computer, app);

                        updated = true;
                    }
                }

                // Next handle app removals
                int i = 0;
                while (i < appGridAdapter.getFullCount()) {
                    boolean foundExistingApp = false;
                    AppObject existingApp = appGridAdapter.getFull(i);

                    // Check if this app is in the latest list
                    for (NvApp app : appList) {
                        if (existingApp.app.getAppId() == app.getAppId()) {
                            foundExistingApp = true;
                            break;
                        }
                    }

                    // This app was removed in the latest app list
                    if (!foundExistingApp) {
                        shortcutHelper.disableAppShortcut(computer, existingApp.app, getString(R.string.app_removed_from_pc));
                        appGridAdapter.removeApp(existingApp);
                        updated = true;

                        // Check this same index again because the item at i+1 is now at i after
                        // the removal
                        continue;
                    }

                    // Move on to the next item
                    i++;
                }

                if (updated) {
                    appGridAdapter.notifyDataSetChanged();
                }
                showTabs();
            }
        });
    }

    private void showRow() {
        android.widget.FrameLayout container = findViewById(R.id.appFragmentContainer);
        if (isFinishing() || isChangingConfigurations() || container == null || appGridAdapter == null) {
            return;
        }
        container.removeAllViews();
        container.addView(new com.limelight.ui.GameRow(this, appGridAdapter, uuidString, computerName,
                findViewById(R.id.backdrop), this::launch));
        // The PC's name is under the games now
        findViewById(R.id.appListText).setAlpha(0f);
    }

    private void launch(AppObject app, View card) {
        // A starts at once; only another game already running asks first. The options are on X.
        Runnable start = () -> ServerHelper.doStart(AppView.this, app.app, computer, managerBinder,
                prefConfig.useVirtualDisplay);
        Runnable checked = () -> {
            if (prefConfig.useVirtualDisplay && !(computer.vDisplaySupported && computer.vDisplayDriverReady)) {
                UiHelper.displayVdisplayConfirmationDialog(AppView.this, computer,
                        () -> ServerHelper.doStart(AppView.this, app.app, computer, managerBinder, true),
                        null);
            } else {
                start.run();
            }
        };

        if (lastRunningAppId == 0 || com.limelight.nvstream.http.NvHTTP.closing(computer.serverCert)) {
            // Already closing: nothing left to ask, the loading screen waits for the PC
            checked.run();
        } else if (lastRunningAppId == app.app.getAppId() ||
                NvApp.REMOTE_INPUT_UUID.equals(app.app.getAppUUID())) {
            // Resuming, or taking the controls only, closes nothing
            start.run();
        } else {
            NvApp running = null;
            for (int i = 0; i < appGridAdapter.getFullCount(); i++) {
                if (appGridAdapter.getFull(i).app.getAppId() == lastRunningAppId) {
                    running = appGridAdapter.getFull(i).app;
                }
            }
            NvApp current = running != null ? running
                    : new NvApp(getString(R.string.running_unknown), null, lastRunningAppId, false);
            com.limelight.ui.RunningDialog.show(AppView.this, uuidString,
                    running != null ? running.getAppName() : getString(R.string.running_unknown),
                    lastRunningAppId, app.app.getAppName(), app.app.getAppId(),
                    () -> ServerHelper.doStart(AppView.this, current, computer, managerBinder,
                            prefConfig.useVirtualDisplay),
                    checked);
        }
    }

    public static class AppObject {
        public final NvApp app;
        public boolean isRunning;
        public boolean isHidden;

        public AppObject(NvApp app) {
            if (app == null) {
                throw new IllegalArgumentException("app must not be null");
            }
            this.app = app;
        }

        @Override
        public String toString() {
            return app.getAppName();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            com.limelight.utils.UiHelper.hideStatusBar(this);
        }
    }
}
