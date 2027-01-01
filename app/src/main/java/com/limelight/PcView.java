package com.limelight;

import com.limelight.utils.StreamMode;
import android.widget.TextView;
import com.limelight.utils.Vpn;
import com.limelight.utils.AutoConnect;
import com.limelight.computers.ComputerDatabaseManager;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.UnknownHostException;

import com.limelight.binding.PlatformBinding;
import com.limelight.binding.crypto.AndroidCryptoProvider;
import com.limelight.computers.ComputerManagerListener;
import com.limelight.computers.ComputerManagerService;
import com.limelight.grid.PcGridAdapter;
import com.limelight.grid.assets.DiskAssetLoader;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.http.PairingManager.PairState;
import com.limelight.nvstream.wol.WakeOnLanSender;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.StreamSettings;
import com.limelight.profiles.ProfilesManager;
import com.limelight.utils.Dialog;
import com.limelight.utils.HelpLauncher;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.UiHelper;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Toast;
import android.widget.AdapterView.AdapterContextMenuInfo;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import org.xmlpull.v1.XmlPullParserException;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class PcView extends AppCompatActivity {
    private RelativeLayout noPcFoundLayout;
    private PcGridAdapter pcGridAdapter;
    private ShortcutHelper shortcutHelper;
    private ComputerManagerService.ComputerManagerBinder managerBinder;
    private boolean freezeUpdates, runningPolling, inForeground, completeOnCreateCalled;
    private ComputerDetails.AddressTuple pendingPairingAddress;
    private String pendingPairingPin, pendingPairingPassphrase;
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

                    // Now make the binder visible
                    managerBinder = localBinder;

                    // Start updates
                    startComputerUpdates();

                    // Away from home: remote profile and VPN before anything is tapped
                    runOnUiThread(() -> chooseSide());

                    // Force a keypair to be generated early to avoid discovery delays
                    new AndroidCryptoProvider(PcView.this).getClientCertificate();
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

        // Only reinitialize views if completeOnCreate() was called
        // before this callback. If it was not, completeOnCreate() will
        // handle initializing views with the config change accounted for.
        // This is not prone to races because both callbacks are invoked
        // in the main thread.
        if (completeOnCreateCalled) {
            // Reinitialize views just in case orientation changed
            initializeViews();
        }

            }


    private void countPads() {
        android.widget.TextView button = findViewById(R.id.padsButton);
        if (button != null) {
            int count = com.limelight.utils.PadMenu.playing(this);
            button.setText(String.valueOf(count));
            button.setContentDescription(getString(R.string.row_pads, count));
        }
    }

    /** A gamepad switched on or off while this screen is looked at. */
    private final android.hardware.input.InputManager.InputDeviceListener gamepads =
            new android.hardware.input.InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int deviceId) { countPads(); }
                @Override public void onInputDeviceRemoved(int deviceId) { countPads(); }
                @Override public void onInputDeviceChanged(int deviceId) {}
            };

    private void initializeViews() {
        setContentView(R.layout.activity_pc_view);
        com.limelight.ui.Keys.corner(this, false, com.limelight.ui.Keys.SELECT, com.limelight.ui.Keys.OPTIONS);
        com.limelight.ui.Keys.indent(this, com.limelight.ui.PcScreen.margin(this));

        UiHelper.notifyNewRootView(this);

        // The gamepads, as beside the games
        findViewById(R.id.padsButton).setOnClickListener(
                v -> com.limelight.utils.PadMenu.show(this, v, this::countPads));
        countPads();

        // Allow floating expanded PiP overlays while browsing PCs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setShouldDockBigOverlays(false);
        }

        // Set default preferences if we've never been run
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false);

        // Set the correct layout for the PC grid
        pcGridAdapter.updateLayoutWithPreferences(this, PreferenceConfiguration.readPreferences(this));

        // Setup the list view
        View settingsButton = findViewById(R.id.settingsButton);
        View addComputerButton = findViewById(R.id.manuallyAddPc);
        View helpButton = findViewById(R.id.helpButton);

        settingsButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PcView.this, StreamSettings.class));
            }
        });
        addComputerButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showSetup();
            }
        });
        helpButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HelpLauncher.launchSetupGuide(PcView.this);
            }
        });
        findViewById(R.id.updateButton).setOnClickListener(view -> com.limelight.utils.Updater.install(this));
        findViewById(R.id.bluetoothButton).setOnClickListener(view -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
            } catch (android.content.ActivityNotFoundException ignored) {
                // No such screen on this device
            }
        });
        android.widget.FrameLayout screen = findViewById(R.id.pcScreen);
        screen.addView(new com.limelight.ui.PcScreen(this, pcGridAdapter, new com.limelight.ui.PcScreen.Actions() {
            @Override
            public void open(ComputerObject computer, View from) {
                openComputer(computer, from);
            }

            @Override
            public void resume(ComputerObject computer) {
                resumeGame(computer);
            }

            @Override
            public void wake(ComputerObject computer) {
                doWakeOnLan(computer.details);
            }
        }));

        noPcFoundLayout = findViewById(R.id.no_pc_found_layout);
        if (pcGridAdapter.getCount() == 0) {
            noPcFoundLayout.setVisibility(View.VISIBLE);
        }
        else {
            noPcFoundLayout.setVisibility(View.INVISIBLE);
        }
        pcGridAdapter.notifyDataSetChanged();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);


        // Assume we're in the foreground when created to avoid a race
        // between binding to CMS and onResume()
        inForeground = true;

        // Create a GLSurfaceView to fetch GLRenderer unless we have
        // a cached result already.
        final GlPreferences glPrefs = GlPreferences.readPreferences(this);
        if (!glPrefs.savedFingerprint.equals(Build.FINGERPRINT) || glPrefs.glRenderer.isEmpty()) {
            GLSurfaceView surfaceView = new GLSurfaceView(this);
            surfaceView.setRenderer(new GLSurfaceView.Renderer() {
                @Override
                public void onSurfaceCreated(GL10 gl10, EGLConfig eglConfig) {
                    // Save the GLRenderer string so we don't need to do this next time
                    glPrefs.glRenderer = gl10.glGetString(GL10.GL_RENDERER);
                    glPrefs.savedFingerprint = Build.FINGERPRINT;
                    glPrefs.writePreferences();

                    LimeLog.info("Fetched GL Renderer: " + glPrefs.glRenderer);

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            completeOnCreate();
                        }
                    });
                }

                @Override
                public void onSurfaceChanged(GL10 gl10, int i, int i1) {
                }

                @Override
                public void onDrawFrame(GL10 gl10) {
                }
            });
            setContentView(surfaceView);
        }
        else {
            LimeLog.info("Cached GL Renderer: " + glPrefs.glRenderer);
            completeOnCreate();
        }

        Intent intent = getIntent();

        String hostname = intent.getStringExtra("hostname");
        int port = intent.getIntExtra("port", NvHTTP.DEFAULT_HTTP_PORT);
        pendingPairingPin = intent.getStringExtra("pin");
        pendingPairingPassphrase = intent.getStringExtra("passphrase");

        if (hostname != null && pendingPairingPin != null && pendingPairingPassphrase != null) {
            pendingPairingAddress = new ComputerDetails.AddressTuple(hostname, port);
        } else {
            pendingPairingPin = null;
            pendingPairingPassphrase = null;
        }
    }

    private void completeOnCreate() {
        completeOnCreateCalled = true;

        shortcutHelper = new ShortcutHelper(this);

        UiHelper.setLocale(this);

        // Bind to the computer manager service
        bindService(new Intent(PcView.this, ComputerManagerService.class), serviceConnection,
                Service.BIND_AUTO_CREATE);

        pcGridAdapter = new PcGridAdapter(this, PreferenceConfiguration.readPreferences(this));

        initializeViews();
        offerSetup();
    }

    private void startComputerUpdates() {
        // Only allow polling to start if we're bound to CMS, polling is not already running,
        // and our activity is in the foreground.
        if (managerBinder != null && !runningPolling && inForeground) {
            freezeUpdates = false;
            managerBinder.startPolling(new ComputerManagerListener() {
                @Override
                public void notifyComputerUpdated(final ComputerDetails details) {
                    if (!freezeUpdates) {
                        PcView.this.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateComputer(details);
                            }
                        });

                        // Add a launcher shortcut for this PC (off the main thread to prevent ANRs)
                        if (details.pairState == PairState.PAIRED) {
                            shortcutHelper.createAppViewShortcutForOnlineHost(details);
//                        } else
                        }
                            if (pendingPairingAddress != null) {
                            if (
                                details.state == ComputerDetails.State.ONLINE &&
                                details.activeAddress.equals(pendingPairingAddress)
                            ) {
                                PcView.this.runOnUiThread(() -> {
                                    doPair(details, pendingPairingPin, pendingPairingPassphrase);
                                    pendingPairingAddress = null;
                                    pendingPairingPin = null;
                                    pendingPairingPassphrase = null;
                                });
                            }
                        }
                    }
                }
            });
            runningPolling = true;
        }
    }

    private void stopComputerUpdates(boolean wait) {
        if (managerBinder != null) {
            if (!runningPolling) {
                return;
            }

            freezeUpdates = true;

            managerBinder.stopPolling();

            if (wait) {
                managerBinder.waitForPollingStopped();
            }

            runningPolling = false;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (setup != null) {
            setup.dismiss();
        }
        if (managerBinder != null) {
            unbindService(serviceConnection);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        com.limelight.utils.Journal.offer(this);
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .registerInputDeviceListener(gamepads, null);
        countPads();

        // Display a decoder crash notification if we've returned after a crash
        UiHelper.showDecoderCrashDialog(this);

        com.limelight.utils.Updater.lookFor(this, () -> {
            View update = findViewById(R.id.updateButton);
            if (update != null) {
                update.setVisibility(View.VISIBLE);
            }
        });

        
        inForeground = true;
        startComputerUpdates();
        // The settings may just have changed
        chooseSide();
        offerSetup();
    }

    @Override
    protected void onPause() {
        super.onPause();
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .unregisterInputDeviceListener(gamepads);

        inForeground = false;
        stopComputerUpdates(false);
    }

    @Override
    protected void onStop() {
        super.onStop();

        Dialog.closeDialogs();
    }

    /** The options of one PC, from its three dots, a long press or the options button. */
    @Override
    public void openContextMenu(View view) {
        int position = com.limelight.ui.PcScreen.positionOf(view);
        if (position < 0 || position >= pcGridAdapter.getCount()) {
            return;
        }
        pcMenu((ComputerObject) pcGridAdapter.getItem(position));
    }

    private void pcMenu(ComputerObject computer) {
        ComputerDetails details = computer.details;
        java.util.List<com.limelight.ui.GameDialog.Option> options = new java.util.ArrayList<>();
        boolean online = details.state == ComputerDetails.State.ONLINE;
        boolean paired = details.pairState == PairState.PAIRED;
        if (!online) {
            options.add(option(R.string.pc_turn_on, () -> doWakeOnLan(details)));
        } else if (!paired) {
            options.add(option(R.string.pcview_menu_pair_pc, () -> doPair(details, null, null)));
            options.add(option(R.string.pcview_menu_pair_pc_otp, () -> doOTPPair(details)));
        } else if (details.runningGameId != 0) {
            options.add(option(R.string.game_resume, () -> resumeGame(computer)));
            options.add(option(R.string.game_close, () -> quitGame(computer)));
        }
        if (details.serverCert != null) {
            // An empty value means: no favorite, and do not pick one again
            options.add(option(details.uuid.equals(favorite()) ? R.string.favorite_remove : R.string.favorite_add,
                    () -> setFavorite(details.uuid.equals(favorite()) ? "" : details.uuid)));
        }
        options.add(option(R.string.title_pc_vpn,
                () -> com.limelight.utils.VpnMenu.show(this, details.uuid, details.name)));
        if (details.serverCert != null) {
            options.add(option(R.string.pc_folder, () -> chooseFolder(details.uuid, details.name)));
        }
        if (online) {
            options.add(option(R.string.pc_configure, () -> {
                String url = computer.guessManagementUrl();
                if (url == null) {
                    Toast.makeText(this, R.string.pcview_error_no_management_url, Toast.LENGTH_LONG).show();
                } else {
                    HelpLauncher.launchUrl(this, url);
                }
            }));
        }
        options.add(option(R.string.pcview_menu_details, () -> Dialog.displayDialog(this,
                getString(R.string.title_details), details.toString(), false)));
        options.add(option(R.string.pcview_menu_delete_pc, () -> delete(details)));
        int state = online ? R.string.pcview_menu_header_online
                : details.state == ComputerDetails.State.OFFLINE ? R.string.pcview_menu_header_offline
                : R.string.pcview_menu_header_unknown;
        com.limelight.ui.GameDialog.showPc(this, details.name, getString(state),
                online ? 0xFF4ADE80 : 0xFF9B93AC, options);
    }

    private static final int FOLDER_REQUEST = 7421;
    // Kept if Android rebuilds this screen while its folder picker is open
    private static String folderUuid, folderName;

    /** Where this PC's launcher files go: its own folder, or the common one of the settings. */
    private void chooseFolder(String uuid, String name) {
        folderUuid = uuid;
        folderName = name;
        String own = com.limelight.utils.LauncherFileSync.ownFolder(this, uuid);
        if (own == null) {
            pickFolder();
            return;
        }
        String path = android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(own));
        com.limelight.ui.Keys.on(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.pc_folder) + " · " + name)
                .setMessage(path.substring(path.indexOf(':') + 1))
                .setPositiveButton(R.string.auto_export_change, (d, w) -> pickFolder())
                .setNegativeButton(R.string.pc_folder_common, (d, w) ->
                        com.limelight.utils.LauncherFileSync.setOwnFolder(this, uuid, null))
                .show());
    }

    private void pickFolder() {
        try {
            Toast.makeText(this, getString(R.string.pc_folder_pick, folderName), Toast.LENGTH_LONG).show();
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER_REQUEST);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, R.string.auto_export_failed, Toast.LENGTH_LONG).show();
        }
    }

    private com.limelight.ui.GameDialog.Option option(int label, Runnable action) {
        return new com.limelight.ui.GameDialog.Option(getString(label), action);
    }

    private void quitGame(ComputerObject computer) {
        if (managerBinder == null) {
            Toast.makeText(this, R.string.error_manager_not_running, Toast.LENGTH_LONG).show();
            return;
        }
        // Display a confirmation dialog first
        UiHelper.displayQuitConfirmationDialog(this, () -> ServerHelper.doQuit(PcView.this, computer.details,
                new NvApp("app", null, 0, false), managerBinder, null), null);
    }

    private void delete(ComputerDetails details) {
        if (ActivityManager.isUserAMonkey()) {
            LimeLog.info("Ignoring delete PC request from monkey");
            return;
        }
        UiHelper.displayDeletePcConfirmationDialog(this, details, () -> {
            if (managerBinder == null) {
                Toast.makeText(PcView.this, R.string.error_manager_not_running, Toast.LENGTH_LONG).show();
                return;
            }
            removeComputer(details);
        }, null);
    }



    private void doPair(final ComputerDetails computer, String otp, String passphrase) {
        if (computer.state == ComputerDetails.State.OFFLINE || computer.activeAddress == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.pair_pc_offline), Toast.LENGTH_SHORT).show();
            return;
        }
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(PcView.this, getResources().getString(R.string.pairing), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                NvHTTP httpConn;
                String message;
                boolean success = false;
                try {
                    // Stop updates and wait while pairing
                    stopComputerUpdates(true);

                    httpConn = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer),
                            computer.httpsPort, managerBinder.getUniqueId(), computer.serverCert,
                            PlatformBinding.getCryptoProvider(PcView.this));
                    if (httpConn.getPairState() == PairState.PAIRED) {
                        // Don't display any toast, but open the app list
                        message = null;
                        success = true;
                    }
                    else {
                        String pinStr = otp;
                        if (pinStr == null) {
                            pinStr = PairingManager.generatePinString();
                        }

                        // Spin the dialog off in a thread because it blocks
                        if (passphrase == null) {
                            Dialog.displayDialog(PcView.this, getResources().getString(R.string.pair_pairing_title),
                                    getResources().getString(R.string.pair_pairing_msg)+" "+pinStr+"\n\n"+
                                            getResources().getString(R.string.pair_pairing_help), false);
                        } else {
                            Dialog.displayDialog(PcView.this, getResources().getString(R.string.pair_pairing_title),
                                    getResources().getString(R.string.pair_otp_pairing_msg)+"\n\n"+
                                            getResources().getString(R.string.pair_otp_pairing_help), false);
                        }

                        PairingManager pm = httpConn.getPairingManager();

                        PairState pairState = pm.pair(httpConn.getServerInfo(true), pinStr, passphrase);
                        if (pairState == PairState.PIN_WRONG) {
                            message = getResources().getString(R.string.pair_incorrect_pin);
                        }
                        else if (pairState == PairState.FAILED) {
                            if (computer.runningGameId != 0) {
                                message = getResources().getString(R.string.pair_pc_ingame);
                            }
                            else {
                                message = getResources().getString(R.string.pair_fail);
                            }
                        }
                        else if (pairState == PairState.ALREADY_IN_PROGRESS) {
                            message = getResources().getString(R.string.pair_already_in_progress);
                        }
                        else if (pairState == PairState.PAIRED) {
                            // Just navigate to the app view without displaying a toast
                            message = null;
                            success = true;

                            // Pin this certificate for later HTTPS use
                            managerBinder.getComputer(computer.uuid).serverCert = pm.getPairedCert();

                            // Invalidate reachability information after pairing to force
                            // a refresh before reading pair state again
                            managerBinder.invalidateStateForComputer(computer.uuid);
                        }
                        else {
                            // Should be no other values
                            message = null;
                        }
                    }
                } catch (UnknownHostException e) {
                    message = getResources().getString(R.string.error_unknown_host);
                } catch (FileNotFoundException e) {
                    message = getResources().getString(R.string.error_404);
                } catch (XmlPullParserException | IOException e) {
                    e.printStackTrace();
                    message = e.getMessage();
                }

                Dialog.closeDialogs();

                final String toastMessage = message;
                final boolean toastSuccess = success;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (toastMessage != null) {
                            Toast.makeText(PcView.this, toastMessage, Toast.LENGTH_LONG).show();
                        }

                        if (toastSuccess) {
                            // Open the app list after a successful pairing attempt
                            doAppList(computer, true, false);
                        }
                        else {
                            // Start polling again if we're still in the foreground
                            startComputerUpdates();
                        }
                    }
                });
            }
        }).start();
    }

    private void doOTPPair(final ComputerDetails computer) {
        Context context = PcView.this;

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 40);

        final EditText otpInput = new EditText(context);
        otpInput.setHint("PIN");
        otpInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        otpInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(4) });

        final EditText passphraseInput = new EditText(context);
        passphraseInput.setHint(getString(R.string.pair_passphrase_hint));
        passphraseInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(otpInput);
        layout.addView(passphraseInput);

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(context);
        dialogBuilder.setTitle(R.string.pcview_menu_pair_pc_otp);
        dialogBuilder.setView(layout);

        dialogBuilder.setPositiveButton(getString(R.string.proceed), null);

        dialogBuilder.setNegativeButton(getString(R.string.cancel), (dialog, which) -> dialog.dismiss());
        AlertDialog dialog = dialogBuilder.create();
        dialog.show(); com.limelight.ui.Keys.on(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = otpInput.getText().toString();
            String passphrase = passphraseInput.getText().toString();
            if (pin.length() != 4) {
                Toast.makeText(context, getString(R.string.pair_pin_length_msg), Toast.LENGTH_SHORT).show();
                return;
            }
            if (passphrase.length() < 4 ) {
                Toast.makeText(context, getString(R.string.pair_passphrase_length_msg), Toast.LENGTH_SHORT).show();
                return;
            }
            doPair(computer, pin, passphrase);
            dialog.dismiss(); // Manually dismiss the dialog if the input is valid
        });
    }

    private void doWakeOnLan(final ComputerDetails computer) {
        if (computer.state == ComputerDetails.State.ONLINE) {
            Toast.makeText(PcView.this, getResources().getString(R.string.wol_pc_online), Toast.LENGTH_SHORT).show();
            return;
        }

        if (computer.macAddress == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.wol_no_mac), Toast.LENGTH_SHORT).show();
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    WakeOnLanSender.sendWolPacket(computer);
                    message = getResources().getString(R.string.wol_waking_msg);
                } catch (IOException e) {
                    message = getResources().getString(R.string.wol_fail);
                }

                final String toastMessage = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(PcView.this, toastMessage, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void doUnpair(final ComputerDetails computer) {
        if (computer.state == ComputerDetails.State.OFFLINE || computer.activeAddress == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_pc_offline), Toast.LENGTH_SHORT).show();
            return;
        }
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(PcView.this, getResources().getString(R.string.unpairing), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                NvHTTP httpConn;
                String message;
                try {
                    httpConn = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer),
                            computer.httpsPort, managerBinder.getUniqueId(), computer.serverCert,
                            PlatformBinding.getCryptoProvider(PcView.this));
                    if (httpConn.getPairState() == PairState.PAIRED) {
                        httpConn.unpair();
                        if (httpConn.getPairState() == PairState.NOT_PAIRED) {
                            message = getResources().getString(R.string.unpair_success);
                        }
                        else {
                            message = getResources().getString(R.string.unpair_fail);
                        }
                    }
                    else {
                        message = getResources().getString(R.string.unpair_error);
                    }
                } catch (UnknownHostException e) {
                    message = getResources().getString(R.string.error_unknown_host);
                } catch (FileNotFoundException e) {
                    message = getResources().getString(R.string.error_404);
                } catch (XmlPullParserException | IOException e) {
                    message = e.getMessage();
                    e.printStackTrace();
                }

                final String toastMessage = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(PcView.this, toastMessage, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void connectThenOpen(ComputerDetails computer, View view) {
        Intent consent = !Vpn.hasWireGuard(this) ? null : Vpn.consent(this);
        if (consent != null) {
            // Tap the PC again once allowed
            startActivityForResult(consent, 4301);
            return;
        }
        Toast.makeText(this, R.string.auto_vpn_connecting, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean requested = AutoConnect.prepare(getApplicationContext(), computer);
            if (requested) {
                ServerHelper.waitOnline(managerBinder, computer);
            }
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                if (computer.state == ComputerDetails.State.ONLINE) {
                    doAppList(computer, false, false);
                } else {
                    openContextMenu(view);
                }
            });
        }).start();
    }

    private void doAppList(ComputerDetails computer, boolean newlyPaired, boolean showHiddenGames) {
        if (computer.state == ComputerDetails.State.OFFLINE) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_pc_offline), Toast.LENGTH_SHORT).show();
            return;
        }
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }

        Intent i = new Intent(this, AppView.class);
        i.putExtra(AppView.NAME_EXTRA, computer.name);
        i.putExtra(AppView.UUID_EXTRA, computer.uuid);
        i.putExtra(AppView.NEW_PAIR_EXTRA, newlyPaired);
        i.putExtra(AppView.SHOW_HIDDEN_APPS_EXTRA, showHiddenGames);
        startActivity(i);

        // Back from the games leaves the app, there is no PC list to return to
        if (!showHiddenGames) {
            finish();
        }
    }


    private void removeComputer(ComputerDetails details) {
        managerBinder.removeComputer(details);

        new DiskAssetLoader(this).deleteAssetsForComputer(details.uuid);

        // Delete hidden games preference value
        getSharedPreferences(AppView.HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE)
                .edit()
                .remove(details.uuid)
                .apply();

        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerObject computer = (ComputerObject) pcGridAdapter.getItem(i);

            if (details.equals(computer.details)) {
                // Disable or delete shortcuts referencing this PC
                shortcutHelper.disableComputerShortcut(details,
                        getResources().getString(R.string.scut_deleted_pc));

                pcGridAdapter.removeComputer(computer);
                pcGridAdapter.notifyDataSetChanged();

                if (pcGridAdapter.getCount() == 0) {
                    // Show the "Discovery in progress" view
                    noPcFoundLayout.setVisibility(View.VISIBLE);
                }

                break;
            }
        }
    }

    // One PC only: once it is paired, the others are not offered anymore
    private boolean vpnAsked;
    // Once per visit: coming back from the games must show the list
    static boolean favoriteOpened;

    private String favorite() {
        android.content.SharedPreferences prefs =
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        return prefs.getString(StreamMode.KEY_FAVORITE_PC, null);
    }

    private void setFavorite(String uuid) {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                .edit().putString(StreamMode.KEY_FAVORITE_PC, uuid).apply();
        pcGridAdapter.notifyDataSetChanged();
    }

    // The favorite PC opens straight on its games
    private void openGames() {
        if (favoriteOpened || setup != null || !inForeground || isFinishing()) {
            return;
        }
        String favorite = favorite();
        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerDetails details = ((ComputerObject) pcGridAdapter.getItem(i)).details;
            if (details.uuid.equals(favorite) && details.pairState == PairState.PAIRED
                    && details.state == ComputerDetails.State.ONLINE) {
                favoriteOpened = true;
                doAppList(details, false, false);
                return;
            }
        }
    }

    private void chooseSide() {
        final ComputerManagerService.ComputerManagerBinder binder = managerBinder;
        if (binder == null) {
            return;
        }
        // Ask for the VPN right away, once. Coming back from the dialog runs this again
        if (!vpnAsked && AutoConnect.isConfigured(this) && Vpn.hasWireGuard(this)) {
            Intent consent = Vpn.consent(this);
            if (consent != null) {
                vpnAsked = true;
                startActivityForResult(consent, 4301);
                return;
            }
        }
        new Thread(() -> {
            AutoConnect.prepareAtLaunch(getApplicationContext(),
                    new ComputerDatabaseManager(PcView.this).getAllComputers());
        }).start();
    }

    private void updateComputer(ComputerDetails details) {
        ComputerObject existingEntry = null;

        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerObject computer = (ComputerObject) pcGridAdapter.getItem(i);

            // Check if this is the same computer
            if (details.uuid.equals(computer.details.uuid)) {
                existingEntry = computer;
                break;
            }
        }

        if (existingEntry != null) {
            // Replace the information in the existing entry
            existingEntry.details = details;
        }
        else {
            // Add a new entry
            pcGridAdapter.addComputer(new ComputerObject(details));

            // Remove the "Discovery in progress" view
            noPcFoundLayout.setVisibility(View.INVISIBLE);
        }

        // Notify the view that the data has changed
        pcGridAdapter.notifyDataSetChanged();

        // Before there was a choice, the only PC opened by itself: it stays that way
        if (favorite() == null) {
            int paired = 0;
            String uuid = null;
            for (int i = 0; i < pcGridAdapter.getCount(); i++) {
                ComputerDetails known = ((ComputerObject) pcGridAdapter.getItem(i)).details;
                if (known.serverCert != null) {
                    paired++;
                    uuid = known.uuid;
                }
            }
            if (paired == 1) {
                setFavorite(uuid);
            }
        }

        openGames();
    }

    private com.limelight.ui.SetupWizard setup;
    // Offered by itself once per start of the application
    private static boolean setupOffered;

    private void showSetup() {
        if (setup != null || isFinishing() || isDestroyed()) {
            return;
        }
        boolean first = true;
        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            first &= ((ComputerObject) pcGridAdapter.getItem(i)).details.serverCert == null;
        }
        setup = new com.limelight.ui.SetupWizard(this, first);
        setup.show();
        com.limelight.ui.Keys.on(setup);
    }

    /** With no paired PC, the assistant comes up on its own. */
    private void offerSetup() {
        if (!completeOnCreateCalled || setupOffered || pendingPairingAddress != null || getIntent().getStringExtra("hostname") != null) {
            return;
        }
        setupOffered = true;
        new Thread(() -> {
            ComputerDatabaseManager database = new ComputerDatabaseManager(this);
            boolean none = true;
            for (ComputerDetails computer : database.getAllComputers()) {
                none &= computer.serverCert == null;
            }
            database.close();
            if (none) {
                runOnUiThread(this::showSetup);
            }
        }).start();
    }

    public android.widget.BaseAdapter computers() {
        return pcGridAdapter;
    }

    public ComputerManagerService.ComputerManagerBinder binder() {
        return managerBinder;
    }

    /** Blocking: the search stops while a PC is being paired. */
    public void pausePolling() {
        stopComputerUpdates(true);
    }

    public void resumePolling() {
        startComputerUpdates();
    }

    public void setupClosed() {
        setup = null;
        startComputerUpdates();
        // Closing it must not jump into the games
        favoriteOpened = true;
    }

    public void setupDone(String uuid) {
        if (favorite() == null || favorite().isEmpty()) {
            setFavorite(uuid);
        }
    }

    public void openSetupGames(String uuid) {
        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerDetails details = ((ComputerObject) pcGridAdapter.getItem(i)).details;
            if (details.uuid.equals(uuid)) {
                doAppList(details, false, false);
                return;
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FOLDER_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && folderUuid != null) {
                getContentResolver().takePersistableUriPermission(data.getData(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                com.limelight.utils.LauncherFileSync.setOwnFolder(this, folderUuid, data.getData().toString());
                Toast.makeText(this, getString(R.string.pc_folder_done, folderName), Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (requestCode == com.limelight.utils.VpnMenu.FILE_REQUEST && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            // The permission is asked right there, not a second time on coming back
            vpnAsked = true;
            com.limelight.utils.VpnMenu.imported(this, data.getData());
            if (setup != null) {
                setup.refresh();
            }
            return;
        }
    }

    private void openComputer(ComputerObject computer, View from) {
        if (computer.details.state == ComputerDetails.State.UNKNOWN ||
            computer.details.state == ComputerDetails.State.OFFLINE) {
            // A PC away from home only shows up once the VPN is connected
            if (computer.details.serverCert != null && AutoConnect.isConfigured(PcView.this)) {
                connectThenOpen(computer.details, from);
                return;
            }
            // Open the context menu if a PC is offline or refreshing
            openContextMenu(from);
        } else if (computer.details.pairState != PairState.PAIRED) {
            // Pair an unpaired machine by default
            doPair(computer.details, null, null);
        } else {
            doAppList(computer.details, false, false);
        }
    }

    private void resumeGame(ComputerObject computer) {
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }
        ServerHelper.doStart(this, com.limelight.ui.PcScreen.running(this, computer.details), computer.details,
                managerBinder, false);
    }

    public static class ComputerObject {
        public ComputerDetails details;

        public ComputerObject(ComputerDetails details) {
            if (details == null) {
                throw new IllegalArgumentException("details must not be null");
            }
            this.details = details;
        }

        @Override
        public String toString() {
            return details.name;
        }
        public String guessManagementUrl() {
            if (details.activeAddress == null) return null;
            return "https://" + details.activeAddress.address + ":" + (details.guessExternalPort() + 1);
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
