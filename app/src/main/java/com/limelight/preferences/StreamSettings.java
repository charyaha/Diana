package com.limelight.preferences;

import android.app.AlertDialog;
import static com.limelight.utils.ServerHelper.getActiveDisplay;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.media.MediaCodecInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.app.Activity;
import android.os.Handler;
import android.os.Vibrator;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.fragment.app.DialogFragment;
import androidx.preference.CheckBoxPreference;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Range;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.Toast;

import com.google.gson.Gson;
import com.limelight.utils.LauncherFileSync;
import com.limelight.utils.AutoConnect;
import com.limelight.utils.Vpn;
import com.limelight.binding.input.BuiltinGamepad;
import com.limelight.DebugInfoActivity;
import com.limelight.BuildConfig;
import com.limelight.GameMenu;
import com.limelight.LimeLog;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardControllerConfigurationLoader;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.utils.Dialog;
import com.limelight.utils.FileUriUtils;
import com.limelight.utils.PerformanceDataTracker;
import com.limelight.utils.UiHelper;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;

public class StreamSettings extends AppCompatActivity {
    /** Opened from a PC's games rather than from the main screen. */
    public static final String EXTRA_PC_SCREEN = "pc_screen";
    private PreferenceConfiguration previousPrefs;
    private int previousDisplayPixelCount;

    private SettingsFragment prefsFragment;
    /** The family of settings on screen, -1 on the list of families. */
    private int tab = -1;

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        com.limelight.ui.Keys.follow(this, event);
        int code = event.getKeyCode();
        if (prefsFragment != null && tab >= 0 && (code == android.view.KeyEvent.KEYCODE_BUTTON_B
                || code == android.view.KeyEvent.KEYCODE_BACK)) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                prefsFragment.goHome();
            }
            return true;
        }
        if (prefsFragment != null && (code == android.view.KeyEvent.KEYCODE_BUTTON_L1
                || code == android.view.KeyEvent.KEYCODE_BUTTON_R1)) {
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                prefsFragment.stepTab(code == android.view.KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    // HACK for Android 9
    static DisplayCutout displayCutoutP;

    void reloadSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();
            previousDisplayPixelCount = mode.getPhysicalWidth() * mode.getPhysicalHeight();
        }
        prefsFragment = new SettingsFragment(PreferenceConfiguration.readPreferences(
                this,
                PreferenceManager.getDefaultSharedPreferences(this)
        ));
        getSupportFragmentManager().beginTransaction().replace(
                R.id.stream_settings, prefsFragment
        ).commitAllowingStateLoss();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
//        setTheme(R.style.AppTheme);
        // Nothing is restored: the settings are put up anew, and Android cannot rebuild that
        // fragment by itself (it would crash when coming back to this screen)
        super.onCreate(null);

        previousPrefs = PreferenceConfiguration.readPreferences(this);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_stream_settings);
        com.limelight.ui.TopStatus.add(this, true);
        com.limelight.ui.Keys.corner(this, true, com.limelight.ui.Keys.SELECT, com.limelight.ui.Keys.BACK,
                com.limelight.ui.Keys.TABS);

//        UiHelper.notifyNewRootView(this);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (com.limelight.utils.PcSettings.folderPicked(this, requestCode, resultCode, data)) {
            reloadSettings();
        }
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();

        // We have to use this hack on Android 9 because we don't have Display.getCutout()
        // which was added in Android 10.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            // Insets can be null when the activity is recreated on screen rotation
            // https://stackoverflow.com/questions/61241255/windowinsets-getdisplaycutout-is-null-everywhere-except-within-onattachedtowindo
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                displayCutoutP = insets.getDisplayCutout();
            }
        }

        reloadSettings();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();

            // If the display's physical pixel count has changed, we consider that it's a new display
            // and we should reload our settings (which include display-dependent values).
            //
            // NB: We aren't using displayId here because that stays the same (DEFAULT_DISPLAY) when
            // switching between screens on a foldable device.
            if (mode.getPhysicalWidth() * mode.getPhysicalHeight() != previousDisplayPixelCount) {
                reloadSettings();
            }
        }
    }

    @Override
    // NOTE: This will NOT be called on Android 13+ with android:enableOnBackInvokedCallback="true"
    public void onBackPressed() {
        if (prefsFragment != null && tab >= 0) {
            prefsFragment.goHome();
            return;
        }
        finish();

        // Language changes are handled via configuration changes in Android 13+,
        // so manual activity relaunching is no longer required.
        PreferenceConfiguration newPrefs = PreferenceConfiguration.readPreferences(this);
        if (!newPrefs.language.equals(previousPrefs.language)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                // Restart the PC view to apply UI changes
                Intent intent = new Intent(this, PcView.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent, null);
            } else {
                if (newPrefs.language == PreferenceConfiguration.DEFAULT_LANGUAGE) {
                    Toast.makeText(this, "Language has been reset to default, please restart the app!", Toast.LENGTH_LONG).show();
                    System.exit(0);
                }
            }
        }
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {
        private int nativeResolutionStartIndex = Integer.MAX_VALUE;
        private boolean nativeFramerateShown = false;

        private PreferenceConfiguration prevPrefConfig;

        public SettingsFragment(PreferenceConfiguration prefCfg) {
            prevPrefConfig = prefCfg;
        }

        protected SharedPreferences getPrefs() {
            return getPreferenceManager().getSharedPreferences();
        }

        private void setValue(String preferenceKey, String value) {
            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            pref.setValue(value);
        }

        private void appendPreferenceEntry(ListPreference pref, String newEntryName, String newEntryValue) {
            CharSequence[] newEntries = Arrays.copyOf(pref.getEntries(), pref.getEntries().length + 1);
            CharSequence[] newValues = Arrays.copyOf(pref.getEntryValues(), pref.getEntryValues().length + 1);

            // Add the new option
            newEntries[newEntries.length - 1] = newEntryName;
            newValues[newValues.length - 1] = newEntryValue;

            pref.setEntries(newEntries);
            pref.setEntryValues(newValues);
        }

        private void addNativeResolutionEntry(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean portrait, boolean is_custom) {
            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);

            String newName;

            if (insetsRemoved) {
                newName = getResources().getString(R.string.resolution_prefix_native_fullscreen);
            }
            else {
                newName = is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native);
            }

            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                if (portrait) {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_portrait);
                }
                else {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_landscape);
                }
            }

            newName += " ("+nativeWidth+"x"+nativeHeight+")";

            String newValue = nativeWidth+"x"+nativeHeight;

            // Check if the native resolution is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (newValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    return;
                }
            }

            if (pref.getEntryValues().length < nativeResolutionStartIndex) {
                nativeResolutionStartIndex = pref.getEntryValues().length;
            }
            appendPreferenceEntry(pref, newName, newValue);
        }

        private void addNativeResolutionEntries(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean is_custom) {
            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                addNativeResolutionEntry(nativeHeight, nativeWidth, insetsRemoved, true, is_custom);
            }
            addNativeResolutionEntry(nativeWidth, nativeHeight, insetsRemoved, false, is_custom);
        }

        private void addNativeFrameRateEntry(float framerate, boolean is_custom) {
            if (!is_custom) {
                framerate = Math.round(framerate);
                if (framerate == 0) {
                    return;
                }
            }

            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.FPS_PREF_STRING);
            String fpsValue = is_custom ? Float.toString(framerate) : Integer.toString(Math.round(framerate));
            String fpsName = (is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native)) +
                    " (" + fpsValue + " " + getResources().getString(R.string.fps_suffix_fps) + ")";

            // Check if the native frame rate is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (fpsValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    nativeFramerateShown = false;
                    return;
                }
            }

            appendPreferenceEntry(pref, fpsName, fpsValue);
            nativeFramerateShown = true;
        }

        private void removeValue(String preferenceKey, String value, Runnable onMatched) {
            int matchingCount = 0;

            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            // Count the number of matching entries we'll be removing
            for (CharSequence seq : pref.getEntryValues()) {
                if (seq.toString().equalsIgnoreCase(value)) {
                    matchingCount++;
                }
            }

            // Create the new arrays
            CharSequence[] entries = new CharSequence[pref.getEntries().length-matchingCount];
            CharSequence[] entryValues = new CharSequence[pref.getEntryValues().length-matchingCount];
            int outIndex = 0;
            for (int i = 0; i < pref.getEntryValues().length; i++) {
                if (pref.getEntryValues()[i].toString().equalsIgnoreCase(value)) {
                    // Skip matching values
                    continue;
                }

                entries[outIndex] = pref.getEntries()[i];
                entryValues[outIndex] = pref.getEntryValues()[i];
                outIndex++;
            }

            if (pref.getValue().equalsIgnoreCase(value)) {
                onMatched.run();
            }

            // Update the preference with the new list
            pref.setEntries(entries);
            pref.setEntryValues(entryValues);
        }

        private void resetBitrateToDefault(SharedPreferences prefs, String res, String fps) {
            if (res == null) {
                res = prefs.getString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION);
            }
            if (fps == null) {
                fps = prefs.getString(PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS);
            }

            prefs.edit()
                    .putInt(PreferenceConfiguration.BITRATE_PREF_STRING,
                            PreferenceConfiguration.getDefaultBitrate(res, fps))
                    .apply();
        }

        @NonNull
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            View view = super.onCreateView(inflater, container, savedInstanceState);
            float dp = getResources().getDisplayMetrics().density;
            android.widget.LinearLayout page = new android.widget.LinearLayout(requireContext());
            page.setOrientation(android.widget.LinearLayout.VERTICAL);
            // The whole screen: the families alone would only take the width of their drawings
            page.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
            heading = new android.widget.TextView(requireContext());
            heading.setTextSize(20);
            heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            heading.setTextColor(0xFFFFFFFF);
            heading.setPadding((int) (24 * dp), (int) (8 * dp), (int) (24 * dp), (int) (8 * dp));
            heading.setOnClickListener(v -> goHome());
            page.addView(heading, new android.widget.LinearLayout.LayoutParams(-2, -2));
            android.widget.FrameLayout both = new android.widget.FrameLayout(requireContext());
            both.addView(view, new android.widget.FrameLayout.LayoutParams(-1, -1));
            home = tabs.home(requireContext(), this::openTab);
            both.addView(home, new android.widget.FrameLayout.LayoutParams(-1, -1));
            page.addView(both, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));
            list = view;
            // A row changed with left and right must keep the selection
            getListView().setItemAnimator(null);
            StreamSettings screen = (StreamSettings) requireActivity();
            if (screen.tab >= 0) {
                openTab(Math.min(tabs.count() - 1, screen.tab));
            } else {
                showHome(0);
            }
            UiHelper.applyStatusBarPadding(page);
            return page;
        }

        private static final int WALLPAPER_PICTURE = 4302;
        private SettingsTabs tabs;
        private android.widget.TextView heading;
        private View home, list;

        private void showHome(int focus) {
            heading.setText(R.string.settings_title_list);
            list.setVisibility(View.GONE);
            home.setVisibility(View.VISIBLE);
            home.post(() -> tabs.focus(focus));
        }

        void goHome() {
            StreamSettings screen = (StreamSettings) requireActivity();
            int from = screen.tab;
            screen.tab = -1;
            showHome(Math.max(0, from));
        }

        private void openTab(int position) {
            ((StreamSettings) requireActivity()).tab = position;
            tabs.show(position);
            heading.setText("\u2039   " + getString(tabs.title(position)));
            home.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
            getListView().scrollToPosition(0);
            getListView().post(() -> {
                for (int i = 0; i < getListView().getChildCount(); i++) {
                    if (getListView().getChildAt(i).requestFocus()) {
                        break;
                    }
                }
            });
        }

        /** L1 and R1. */
        void stepTab(int by) {
            StreamSettings screen = (StreamSettings) requireActivity();
            if (tabs == null || tabs.count() == 0 || screen.tab < 0) {
                return;
            }
            openTab((screen.tab + by + tabs.count()) % tabs.count());
        }

        /** Each line shows its value on the right, which left and right change. */
        @NonNull
        @Override
        @SuppressWarnings("RestrictedApi")
        protected androidx.recyclerview.widget.RecyclerView.Adapter<?> onCreateAdapter(
                @NonNull PreferenceScreen screen) {
            return new androidx.preference.PreferenceGroupAdapter(screen) {
                @Override
                public void onBindViewHolder(@NonNull androidx.preference.PreferenceViewHolder holder, int position) {
                    super.onBindViewHolder(holder, position);
                    decorate(holder, getItem(position));
                }
            };
        }

        private final java.util.Map<String, int[]> pictureRows = new java.util.HashMap<>();

        private void decorate(androidx.preference.PreferenceViewHolder holder, Preference preference) {
            ViewGroup frame = (ViewGroup) holder.findViewById(android.R.id.widget_frame);
            if (frame == null || preference == null) {
                return;
            }
            android.widget.TextView value = frame.findViewWithTag("value");
            int[] picture = pictureRows.get(preference.getKey());
            CharSequence shown = null;
            if (picture != null) {
                shown = com.limelight.utils.StreamMode.imageValue(requireContext(),
                        com.limelight.utils.StreamMode.currentPc(requireContext()), picture[0] == 1, picture[1]);
            } else if (preference instanceof ListPreference) {
                shown = ((ListPreference) preference).getEntry();
            }
            if (value == null && shown != null) {
                float dp = getResources().getDisplayMetrics().density;
                value = new android.widget.TextView(requireContext());
                value.setTag("value");
                value.setTextColor(0xFFFFFFFF);
                value.setTextSize(14);
                value.setGravity(android.view.Gravity.CENTER);
                value.setMinWidth((int) (110 * dp));
                value.setMaxWidth((int) (260 * dp));
                value.setSingleLine();
                value.setPadding((int) (14 * dp), (int) (6 * dp), (int) (14 * dp), (int) (6 * dp));
                android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
                pill.setColor(0x40808080);
                pill.setCornerRadius(12 * dp);
                value.setBackground(pill);
                frame.addView(value);
            }
            if (value != null) {
                value.setVisibility(shown == null ? View.GONE : View.VISIBLE);
                value.setText(shown == null ? "" : "\u2039  " + shown + "  \u203A");
            }
            if (shown != null) {
                frame.setVisibility(View.VISIBLE);
            }
            boolean ours = picture != null || preference instanceof ListPreference;
            if (ours) {
                holder.itemView.setTag(R.id.settings_steps, true);
                holder.itemView.setOnKeyListener((v, code, event) -> {
                    if (code != android.view.KeyEvent.KEYCODE_DPAD_LEFT
                            && code != android.view.KeyEvent.KEYCODE_DPAD_RIGHT || !preference.isEnabled()) {
                        return false;
                    }
                    if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                        step(preference, code == android.view.KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                    }
                    return true;
                });
            } else if (holder.itemView.getTag(R.id.settings_steps) != null) {
                holder.itemView.setTag(R.id.settings_steps, null);
                holder.itemView.setOnKeyListener(null);
            }
        }

        private void step(Preference preference, int by) {
            int[] picture = pictureRows.get(preference.getKey());
            if (picture != null) {
                com.limelight.utils.StreamMode.stepImage(requireContext(),
                        com.limelight.utils.StreamMode.currentPc(requireContext()), picture[0] == 1, picture[1], by);
                RecyclerView.Adapter<?> adapter = getListView().getAdapter();
                // Redrawn in place, the selection stays on the line
                for (int i = 0; adapter != null && i < getListView().getChildCount(); i++) {
                    RecyclerView.ViewHolder holder = getListView().getChildViewHolder(getListView().getChildAt(i));
                    @SuppressWarnings("RestrictedApi")
                    Preference item = ((androidx.preference.PreferenceGroupAdapter) adapter)
                            .getItem(holder.getBindingAdapterPosition());
                    if (item == preference) {
                        decorate((androidx.preference.PreferenceViewHolder) holder, preference);
                    }
                }
                return;
            }
            ListPreference list = (ListPreference) preference;
            CharSequence[] values = list.getEntryValues();
            int next = Math.floorMod(list.findIndexOfValue(list.getValue()) + by, values.length);
            String value = values[next].toString();
            if (list.callChangeListener(value)) {
                list.setValue(value);
            }
        }

        /** The picture of this PC, at home and away, as lines of the page itself. */
        private void addPictureRows() {
            PreferenceCategory category = findPreference("category_mode");
            Preference more = findPreference("app_picture");
            if (category == null || more == null || !more.isVisible()) {
                return;
            }
            more.setTitle(R.string.list_more_picture);
            // The two places head their own lines
            category.setTitle(null);
            int[] names = {R.string.row_resolution, R.string.row_fps, R.string.row_rate};
            int order = -10;
            for (int side = 1; side >= 0; side--) {
                Preference head = new Preference(requireContext());
                head.setKey("picture_head" + side);
                head.setTitle(side == 1 ? R.string.setup_card_local : R.string.setup_step_access);
                head.setSelectable(false);
                head.setPersistent(false);
                head.setIconSpaceReserved(false);
                head.setOrder(order++);
                category.addPreference(head);
                for (int field = 0; field < names.length; field++) {
                    Preference row = new Preference(requireContext());
                    row.setKey("picture_" + side + field);
                    row.setTitle(names[field]);
                    row.setPersistent(false);
                    row.setIconSpaceReserved(false);
                    row.setOrder(order++);
                    int home = side, which = field;
                    pictureRows.put(row.getKey(), new int[]{side, field});
                    row.setOnPreferenceClickListener(p -> {
                        step(p, 1);
                        return true;
                    });
                    category.addPreference(row);
                }
            }
        }

        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState, boolean unused) {
            return super.onCreateView(inflater, container, savedInstanceState);
        }

        @Override
        public void onCreatePreferences(Bundle bundle, String s) {
            initializePreferences();
        }

        public void initializePreferences() {
            addPreferencesFromResource(R.xml.preferences);
            PreferenceScreen screen = getPreferenceScreen();

            AppCompatActivity activity = (AppCompatActivity) requireActivity();
            PackageManager pm = activity.getPackageManager();

            // hide on-screen controls category on non touch screen devices
            if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
                PreferenceCategory category = findPreference("category_onscreen_controls");
                if (category != null) {
                    screen.removePreference(category);
                }
                category = findPreference("category_special_key_layout");
                if (category != null) {
                    screen.removePreference(category);
                }
            }

            // Hide remote desktop mouse mode on pre-Oreo (which doesn't have pointer capture)
            // and NVIDIA SHIELD devices (which support raw mouse input in pointer capture mode)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    getActivity().getPackageManager().hasSystemFeature("com.nvidia.feature.shield")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_input_settings");
                category.removePreference(findPreference("checkbox_absolute_mouse_mode"));
            }

            // Hide gamepad motion sensor option when running on OSes before Android 12.
            // Support for motion, LED, battery, and other extensions were introduced in S.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_gamepad_motion_sensors"));
            }

            // Hide gamepad motion sensor fallback option if the device has no gyro or accelerometer
            if (!pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER) &&
                    !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_GYROSCOPE)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_force_device_motion"));
                category.removePreference(findPreference("checkbox_gamepad_motion_fallback"));
            }

            // Hide USB driver options on devices without USB host support
            if (!pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_usb_bind_all"));
                category.removePreference(findPreference("checkbox_usb_driver"));
            }

            // Remove PiP mode on devices pre-Oreo, where the feature is not available (some low RAM devices),
            // and on Fire OS where it violates the Amazon App Store guidelines for some reason.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !pm.hasSystemFeature("android.software.picture_in_picture") ||
                    pm.hasSystemFeature("com.amazon.software.fireos")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_ui_settings");
                category.removePreference(findPreference("checkbox_enable_pip"));
            }

            // Fire TV apps are not allowed to use WebViews or browsers, so hide the Help category
            /*if (getActivity().getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_help");
                screen.removePreference(category);
            }*/
            PreferenceCategory category_gamepad_settings =
                    (PreferenceCategory) findPreference("category_gamepad_settings");
            // Remove the vibration options if the device can't vibrate
            if (!((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasVibrator()) {
                category_gamepad_settings.removePreference(findPreference("checkbox_vibrate_fallback"));
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
                // The entire OSC category may have already been removed by the touchscreen check above
                PreferenceCategory category = findPreference("category_onscreen_controls");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_vibrate_osc"));
                }
                category = findPreference("category_special_key_layout");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_vibrate_keyboard"));
                }
                category = findPreference("category_gamepad_settings");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_enable_device_rumble"));
                }
            }
            else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasAmplitudeControl()) {
                // Remove the vibration strength selector of the device doesn't have amplitude control
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
            }

            // Check custom resolution
            String customResStr = prevPrefConfig.customResolution;
            if(customResStr != null && !customResStr.isEmpty()){
                String[] resolutionSegments = customResStr.split("x");
                if(resolutionSegments.length == 2){
                    try {
                        addNativeResolutionEntries(Integer.parseInt(resolutionSegments[0]), Integer.parseInt(resolutionSegments[1]), false, true);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            
            // Check custom refresh rate
            String customRefreshRateStr = prevPrefConfig.customRefreshRate;
            if (customRefreshRateStr != null && !customRefreshRateStr.isEmpty()) {
                try {
                    float customRefreshRateValue = Float.parseFloat(customRefreshRateStr);
                    if (customRefreshRateValue > 0) {
                        addNativeFrameRateEntry(customRefreshRateValue, true);
                    }
                } catch (NumberFormatException e) {
                    getPrefs().edit().remove(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING).apply();
                }
            }

            Display display = activity.getWindowManager().getDefaultDisplay();
            float maxSupportedFps = display.getRefreshRate();

            // Hide non-supported resolution/FPS combinations
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int maxSupportedResW = 0;

                // Add a native resolution with any insets included for users that don't want content
                // behind the notch of their display
                boolean hasInsets = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout;

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Use the much nicer Display.getCutout() API on Android 10+
                        cutout = display.getCutout();
                    }
                    else {
                        // Android 9 only
                        cutout = displayCutoutP;
                    }

                    if (cutout != null) {
                        int widthInsets = cutout.getSafeInsetLeft() + cutout.getSafeInsetRight();
                        int heightInsets = cutout.getSafeInsetBottom() + cutout.getSafeInsetTop();

                        if (widthInsets != 0 || heightInsets != 0) {
                            DisplayMetrics metrics = new DisplayMetrics();
                            display.getRealMetrics(metrics);

                            int width = Math.max(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);
                            int height = Math.min(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);

                            addNativeResolutionEntries(width, height, false, false);
                            hasInsets = true;
                        }
                    }
                }

                // Always allow resolutions that are smaller or equal to the active
                // display resolution because decoders can report total non-sense to us.
                // For example, a p201 device reports:
                // AVC Decoder: OMX.amlogic.avc.decoder.awesome
                // HEVC Decoder: OMX.amlogic.hevc.decoder.awesome
                // AVC supported width range: 64 - 384
                // HEVC supported width range: 64 - 544
                for (Display.Mode candidate : display.getSupportedModes()) {
                    // Some devices report their dimensions in the portrait orientation
                    // where height > width. Normalize these to the conventional width > height
                    // arrangement before we process them.

                    int width = Math.max(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());
                    int height = Math.min(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());

                    // Some TVs report strange values here, so let's avoid native resolutions on a TV
                    // unless they report greater than 4K resolutions.
                    if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                            (width > 3840 || height > 2160)) {
                        addNativeResolutionEntries(width, height, hasInsets, false);
                    }

                    if ((width >= 3840 || height >= 2160) && maxSupportedResW < 3840) {
                        maxSupportedResW = 3840;
                    }
                    else if ((width >= 2560 || height >= 1440) && maxSupportedResW < 2560) {
                        maxSupportedResW = 2560;
                    }
                    else if ((width >= 1920 || height >= 1080) && maxSupportedResW < 1920) {
                        maxSupportedResW = 1920;
                    }

                    if (candidate.getRefreshRate() > maxSupportedFps) {
                        maxSupportedFps = candidate.getRefreshRate();
                    }
                }

                // This must be called to do runtime initialization before calling functions that evaluate
                // decoder lists.
                MediaCodecHelper.initialize(getContext(), GlPreferences.readPreferences(requireContext()).glRenderer);

                MediaCodecInfo avcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/avc", -1);
                MediaCodecInfo hevcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/hevc", -1);

                if (avcDecoder != null) {
                    Range<Integer> avcWidthRange = avcDecoder.getCapabilitiesForType("video/avc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("AVC supported width range: "+avcWidthRange.getLower()+" - "+avcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (avcWidthRange.contains(1280)) {
                        if (avcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (avcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                if (hevcDecoder != null) {
                    Range<Integer> hevcWidthRange = hevcDecoder.getCapabilitiesForType("video/hevc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("HEVC supported width range: "+hevcWidthRange.getLower()+" - "+hevcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (hevcWidthRange.contains(1280)) {
                        if (hevcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (hevcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                LimeLog.info("Maximum resolution slot: "+maxSupportedResW);

                if (maxSupportedResW != 0) {
                    if (maxSupportedResW < 3840) {
                        // 4K is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_4K, PreferenceConfiguration.RES_1440P);
                    }
                    if (maxSupportedResW < 2560) {
                        // 1440p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1440P, PreferenceConfiguration.RES_1080P);
                    }
                    if (maxSupportedResW < 1920) {
                        // 1080p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1080P, PreferenceConfiguration.RES_720P);
                    }
                    // Never remove 720p
                }
            }
            else {
                // We can get the true metrics via the getRealMetrics() function (unlike the lies
                // that getWidth() and getHeight() tell to us).
                DisplayMetrics metrics = new DisplayMetrics();
                display.getRealMetrics(metrics);
                int width = Math.max(metrics.widthPixels, metrics.heightPixels);
                int height = Math.min(metrics.widthPixels, metrics.heightPixels);
                addNativeResolutionEntries(width, height, false, false);
            }

            if (!PreferenceConfiguration.readPreferences(this.getActivity()).unlockFps) {
                // We give some extra room in case the FPS is rounded down
                if (maxSupportedFps < 118) {
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "120", "90");
                }
                if (maxSupportedFps < 88) {
                    // 1080p is unsupported
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "90", "60");
                }
                // Never remove 30 FPS or 60 FPS
            }
            addNativeFrameRateEntry(maxSupportedFps, false);

            // Android L introduces the drop duplicate behavior of releaseOutputBuffer()
            // that the unlock FPS option relies on to not massively increase latency.
            findPreference(PreferenceConfiguration.UNLOCK_FPS_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    // HACK: We need to let the preference change succeed before reinitializing to ensure
                    // it's reflected in the new layout.
                    reloadSettings();

                    // Allow the original preference change to take place
                    return true;
                }
            });

            // Remove HDR preference for devices below Nougat
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                LimeLog.info("Excluding HDR toggle based on OS");
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_video_settings");
                category.removePreference(findPreference("checkbox_enable_hdr"));
            }
            else {
                Display.HdrCapabilities hdrCaps = display.getHdrCapabilities();
                Log.d("HDR CAP", display + "");
                // We must now ensure our display is compatible with HDR10
                boolean foundHdr10 = false;
                if (hdrCaps != null) {
                    // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                    for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                        if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                            foundHdr10 = true;
                            break;
                        }
                    }
                }

                if (!foundHdr10) {
                    LimeLog.info("Excluding HDR toggle based on display capabilities");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_video_settings");
                    category.removePreference(findPreference("checkbox_enable_hdr"));
                }
                else if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) {
                    LimeLog.info("Disabling HDR toggle on old broken SHIELD TV firmware");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_video_settings");
                    CheckBoxPreference hdrPref = (CheckBoxPreference) category.findPreference("checkbox_enable_hdr");
                    hdrPref.setEnabled(false);
                    hdrPref.setChecked(false);
                    hdrPref.setSummary("Update the firmware on your NVIDIA SHIELD Android TV to enable HDR");
                }
            }

            // Add a listener to the FPS and resolution preference
            // so the bitrate can be auto-adjusted
            findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;

                    // Detect if this value is the native resolution option
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    boolean isNativeRes = true;
                    for (int i = 0; i < values.length; i++) {
                        // Look for a match prior to the start of the native resolution entries
                        if (valueStr.equals(values[i].toString()) && i < nativeResolutionStartIndex) {
                            isNativeRes = false;
                            break;
                        }
                    }

                    // If this is native resolution, show the warning dialog
                    if (isNativeRes) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_res_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, valueStr, null);

                    // Allow the original preference change to take place
                    return true;
                }
            });
            findPreference(PreferenceConfiguration.FPS_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;

                    // If this is native frame rate, show the warning dialog
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    if (nativeFramerateShown && values[values.length - 1].toString().equals(newValue.toString())) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_fps_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, null, valueStr);

                    // Allow the original preference change to take place
                    return true;
                }
            });

            findPreference("checkbox_enable_perf_logging").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    Boolean loggingEnabled = (Boolean) newValue;

                    if(!loggingEnabled) {
                        new PerformanceDataTracker().clearLogs(preference.getContext());
                    }

                    // Allow the original preference change to take place
                    return true;
                }
            });

            Preference _pref;
            _pref = findPreference("import_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference(LauncherFileSync.PREF_FOLDER);
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(preference.getContext());
                    if (prefs.getString(LauncherFileSync.PREF_FOLDER, null) == null) {
                        pickExportFolder();
                    } else {
                        com.limelight.ui.Keys.on(new AlertDialog.Builder(preference.getContext())
                                .setTitle(R.string.title_auto_export_folder)
                                .setPositiveButton(R.string.auto_export_change, (d, w) -> pickExportFolder())
                                .setNegativeButton(R.string.auto_export_disable, (d, w) ->
                                        prefs.edit().remove(LauncherFileSync.PREF_FOLDER).apply())
                                .show());
                    }
                    return true;
                });
            }

            _pref = findPreference(BuiltinGamepad.PREF);
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    pickBuiltinGamepad(preference);
                    return true;
                });
            }

            _pref = findPreference(AutoConnect.KEY_APP_TUNNELS);
            if (_pref != null) {
                vpnEntry = _pref;
                showVpnNames();
                vpnEntry.setOnPreferenceClickListener(preference -> {
                    manageVpn();
                    return true;
                });
            }

            _pref = findPreference(AutoConnect.KEY_VPN_AUTO);
            if (_pref != null) {
                _pref.setOnPreferenceChangeListener((preference, value) -> {
                    Intent consent = Boolean.TRUE.equals(value) && Vpn.hasWireGuard(preference.getContext())
                            ? Vpn.consent(preference.getContext()) : null;
                    if (consent != null) {
                        startActivityForResult(consent, REQUEST_VPN_CONSENT);
                    }
                    return true;
                });
            }

            // Picture and bitrate have their own window
            for (String key : new String[]{"list_resolution", "list_fps", "seekbar_bitrate_kbps",
                    "seekbar_metered_bitrate_kbps", "seekbar_resolution_scale_factor",
                    "edit_diy_w_h", "edit_diy_bitrate", "custom_refresh_rate", "checkbox_unlock_fps"}) {
                _pref = findPreference(key);
                if (_pref != null) {
                    _pref.setVisible(false);
                }
            }
            _pref = findPreference(com.limelight.utils.StreamMode.KEY_PC_VPN);
            if (_pref != null) {
                showPcVpn(_pref);
                _pref.setOnPreferenceClickListener(preference -> {
                    pickPcVpn(preference);
                    return true;
                });
            }

            _pref = findPreference("app_picture");
            if (_pref != null) {
                final Preference entry = _pref;
                entry.setSummary(com.limelight.utils.StreamMode.summary(entry.getContext()));
                entry.setOnPreferenceClickListener(preference -> {
                    com.limelight.utils.StreamMode.choose(requireActivity(),
                            () -> entry.setSummary(com.limelight.utils.StreamMode.summary(entry.getContext())));
                    return true;
                });
            }

            _pref = findPreference("app_shortcuts");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    com.limelight.ui.ShortcutsDialog.show(requireActivity());
                    return true;
                });
            }

            _pref = findPreference("app_wallpaper");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    com.limelight.ui.Wallpaper.choose(requireActivity(), () -> {
                        try {
                            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), WALLPAPER_PICTURE);
                        } catch (android.content.ActivityNotFoundException e) {
                            Toast.makeText(requireActivity(), R.string.wallpaper_failed, Toast.LENGTH_LONG).show();
                        }
                    });
                    return true;
                });
            }

            _pref = findPreference("app_update");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    com.limelight.utils.Updater.check(requireActivity());
                    return true;
                });
            }

            _pref = findPreference("app_journal");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    showJournal(preference.getContext());
                    return true;
                });
            }

            if (requireActivity().getIntent().getBooleanExtra(EXTRA_PC_SCREEN, false)) {
                String uuid = PreferenceManager.getDefaultSharedPreferences(requireActivity())
                        .getString("current_pc", "");
                com.limelight.utils.PcSettings.bind(this, uuid);
                _pref = findPreference("app_pc_folder");
                if (_pref != null) {
                    String name = requireActivity().getIntent().getStringExtra("pc_name");
                    _pref.setSummary(com.limelight.utils.PcSettings.folderSummary(requireActivity(), uuid));
                    _pref.setOnPreferenceClickListener(preference -> {
                        com.limelight.utils.PcSettings.chooseFolder(requireActivity(), uuid,
                                name == null ? "PC" : name, () -> preference.setSummary(
                                        com.limelight.utils.PcSettings.folderSummary(requireActivity(), uuid)));
                        return true;
                    });
                }
            }

            AppSettings.filter(getPreferenceScreen(),
                    requireActivity().getIntent().getBooleanExtra(EXTRA_PC_SCREEN, false));

            _pref = findPreference("app_version");
            if (_pref != null) {
                _pref.setSummary(com.limelight.BuildConfig.VERSION_NAME);
            }

            _pref = findPreference("import_special_button_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_SPECIAL_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference("share_performance_logs");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Context context = preference.getContext();
                        PerformanceDataTracker tracker = new PerformanceDataTracker();
                        String logs = tracker.getLog(context);

                        if (logs == null || logs.trim().isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.toast_no_logs), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        String prefixMessage = context.getString(R.string.email_prefix_message);
                        String emailRecipient = context.getString(R.string.email_recipient);
                        String emailSubject = context.getString(R.string.email_subject);
                        String chooserTitle = context.getString(R.string.email_chooser_title);
                        String noEmailClientsMsg = context.getString(R.string.toast_no_email_clients);

                        try {
                            File cacheDir = context.getCacheDir();
                            File logFile = new File(cacheDir, "artemistics_logs.txt");
                            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                                fos.write(logs.getBytes(StandardCharsets.UTF_8));
                            }

                            Uri logFileUri = FileProvider.getUriForFile(context,
                                    context.getPackageName() + ".fileprovider",
                                    logFile);

                            Intent emailIntent = new Intent(Intent.ACTION_SEND);
                            emailIntent.setType("text/plain");
                            emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{emailRecipient});
                            emailIntent.putExtra(Intent.EXTRA_SUBJECT, emailSubject);
                            emailIntent.putExtra(Intent.EXTRA_TEXT, prefixMessage);
                            emailIntent.putExtra(Intent.EXTRA_STREAM, logFileUri);

                            emailIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                            context.startActivity(Intent.createChooser(emailIntent, chooserTitle));
                        } catch (IOException e) {
                            Log.d("PerformanceDataTracker", "Error creating log file");
                        } catch (android.content.ActivityNotFoundException ex) {
                            Toast.makeText(context, noEmailClientsMsg, Toast.LENGTH_SHORT).show();
                        }
                        return false;
                    }
                });
            }

            _pref = findPreference("export_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        File file = new File(requireActivity().getExternalCacheDir(),"export_settings");
                        if(!file.exists()){
                            file.mkdir();
                        }
                        File file1= getJsonContent(requireActivity(),file);
                        if(file1==null){
                            Toast.makeText(requireActivity(),getString(R.string.pref_error_occurred),Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        Uri uri;
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        String authority= BuildConfig.APPLICATION_ID+".fileprovider";
                        uri = FileProvider.getUriForFile(requireActivity(),authority,file1);
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.setType("application/json");
                        startActivity(Intent.createChooser(intent,getString(R.string.pref_save_keyboard_profile)));
                        return false;
                    }
                });
            }

            _pref = findPreference("pref_debug_info");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(@NonNull Preference preference) {
                        Intent intent=new Intent(requireActivity(), DebugInfoActivity.class);
                        requireActivity().startActivity(intent);
                        return false;
                    }
                });
            }

            EditTextPreference bitrateEditPref = findPreference(PreferenceConfiguration.CUSTOM_BITRATE_PREF_STRING);
            if (bitrateEditPref != null) {
                bitrateEditPref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
                });

                bitrateEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    float bitrateValue = Float.parseFloat(value) * 1000;
                    int bitrate = (int) bitrateValue;
                    SharedPreferences prefs = getPrefs();
                    prefs.edit().putInt(PreferenceConfiguration.BITRATE_PREF_STRING, bitrate).apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_set_success), Toast.LENGTH_SHORT).show();
                    return true;
                });
            }

            EditTextPreference resolutionEditPref = findPreference(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING);
            if (resolutionEditPref != null) {
                resolutionEditPref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_CLASS_TEXT);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(11)});
                });

                resolutionEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    // Verify format: [width]x[height]
                    String[] resolutionSegments = value.split("x");
                    if (resolutionSegments.length != 2) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    try {
                        int width = Integer.parseInt(resolutionSegments[0]);
                        int height = Integer.parseInt(resolutionSegments[1]);
                        
                        if (width <= 0 || height <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        // Save the value and reload settings
                        editAndReload(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, value);

                        return true;
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }

            EditTextPreference customRefreshRatePref = findPreference(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING);
            if (customRefreshRatePref != null) {
                customRefreshRatePref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
                });

                customRefreshRatePref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    
                    try {
                        float refreshRate = Float.parseFloat(value);
                        if (refreshRate <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        
                        // Format to max 3 decimal places
                        String formattedValue = String.format("%.3f", refreshRate);
                        // Remove trailing zeros
                        formattedValue = formattedValue.replaceAll("0+$", "").replaceAll("\\.$", "");

                        editAndReload(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING, formattedValue);

                        return true;
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }

            addPictureRows();
            tabs = new SettingsTabs(getPreferenceScreen(),
                    requireActivity().getIntent().getBooleanExtra(EXTRA_PC_SCREEN, false));
        }

        private void removeEntryFromListAndSetValue(String resolutionPrefString, String entryToRemove, String nextDefault) {
            removeValue(resolutionPrefString, entryToRemove, new Runnable() {
                @Override
                public void run() {
                    SharedPreferences prefs = getPrefs();
                    setValue(resolutionPrefString, nextDefault);
                    resetBitrateToDefault(prefs, null, null);
                }
            });
        }

        private void editAndReload(String prefKey, String newVal) {
            SharedPreferences prefs = getPrefs();
            prefs.edit().putString(prefKey, newVal).apply();

            reloadSettings();
        }

        protected void reloadSettings() {
            // HACK: We need to let the preference change succeed before reinitializing to ensure
            // it's reflected in the new layout.
            final Handler h = new Handler();
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    // Ensure the activity is still open when this timeout expires
                    StreamSettings settingsActivity = (StreamSettings) SettingsFragment.this.getActivity();
                    if (settingsActivity != null) {
                        settingsActivity.reloadSettings();
                    }
                }
            }, 500);
        }

        int READ_REQUEST_CODE = 1001;
        int READ_REQUEST_SPECIAL_CODE = 1002;

        private static final int REQUEST_EXPORT_FOLDER = 4201;

        private void pickBuiltinGamepad(Preference preference) {
            java.util.List<String> labels = new java.util.ArrayList<>();
            java.util.List<String> values = new java.util.ArrayList<>();
            labels.add(getString(R.string.builtin_gamepad_auto));
            values.add(BuiltinGamepad.AUTO);
            labels.add(getString(R.string.builtin_gamepad_off));
            values.add(BuiltinGamepad.OFF);
            for (int id : android.view.InputDevice.getDeviceIds()) {
                android.view.InputDevice dev = android.view.InputDevice.getDevice(id);
                if (dev != null && BuiltinGamepad.isGamepad(dev)) {
                    labels.add(dev.getName());
                    values.add(BuiltinGamepad.key(dev));
                }
            }

            // Profiles keep their own store
            androidx.preference.PreferenceDataStore store = preference.getPreferenceDataStore();
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(preference.getContext());
            String current = store != null ? store.getString(BuiltinGamepad.PREF, BuiltinGamepad.AUTO)
                    : prefs.getString(BuiltinGamepad.PREF, BuiltinGamepad.AUTO);
            com.limelight.ui.Keys.on(new AlertDialog.Builder(preference.getContext())
                    .setTitle(R.string.title_builtin_gamepad)
                    .setSingleChoiceItems(labels.toArray(new String[0]), values.indexOf(current), (d, which) -> {
                        if (store != null) {
                            store.putString(BuiltinGamepad.PREF, values.get(which));
                        } else {
                            prefs.edit().putString(BuiltinGamepad.PREF, values.get(which)).apply();
                        }
                        d.dismiss();
                    })
                    .show());
        }

        private static final int REQUEST_VPN_FILE = 4202;
        private static final int REQUEST_VPN_CONSENT = 4203;
        private Preference vpnEntry;
        private String vpnName;

        private void showVpnNames() {
            if (vpnEntry != null) {
                vpnEntry.setSummary(TextUtils.join(", ", Vpn.names(vpnEntry.getContext())));
            }
        }

        // Every saved VPN, then the line to add one
        private void manageVpn() {
            Context context = requireContext();
            java.util.List<String> names = Vpn.names(context);
            if (names.isEmpty()) {
                pickVpnProtocol();
                return;
            }
            java.util.List<String> lines = new java.util.ArrayList<>(names);
            lines.add(getString(R.string.vpn_add));
            com.limelight.ui.Keys.on(new AlertDialog.Builder(context)
                    .setTitle(R.string.title_app_vpn_tunnels)
                    .setItems(lines.toArray(new String[0]), (d, which) -> {
                        if (which == names.size()) {
                            pickVpnProtocol();
                            return;
                        }
                        String name = names.get(which);
                        com.limelight.ui.Keys.on(new AlertDialog.Builder(context)
                                .setTitle(name)
                                .setPositiveButton(R.string.vpn_delete, (d2, w) -> {
                                    Vpn.delete(context, name);
                                    showVpnNames();
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show());
                    })
                    .show());
        }

        private void pickPcVpn(Preference entry) {
            Context context = entry.getContext();
            java.util.List<String> lines = new java.util.ArrayList<>();
            lines.add(getString(R.string.vpn_none));
            lines.addAll(Vpn.names(context));
            String current = com.limelight.utils.StreamMode.vpnName(context);
            int checked = current == null ? 0 : lines.indexOf(current);
            com.limelight.ui.Keys.on(new AlertDialog.Builder(context)
                    .setTitle(R.string.title_pc_vpn)
                    .setSingleChoiceItems(lines.toArray(new String[0]), checked, (d, which) -> {
                        com.limelight.utils.StreamMode.setVpnName(context, which == 0 ? "" : lines.get(which));
                        showPcVpn(entry);
                        d.dismiss();
                        Intent consent = which == 0 || Vpn.TAILSCALE.equals(Vpn.names(context).get(which - 1))
                                ? null : Vpn.consent(context);
                        if (consent != null) {
                            startActivityForResult(consent, REQUEST_VPN_CONSENT);
                        }
                    })
                    .show());
        }

        private void showPcVpn(Preference entry) {
            String name = com.limelight.utils.StreamMode.vpnName(entry.getContext());
            entry.setSummary(name == null ? getString(R.string.vpn_none) : name);
        }

        private void pickVpnProtocol() {
            com.limelight.ui.Keys.on(new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.vpn_protocol)
                    .setItems(new String[]{"WireGuard", Vpn.TAILSCALE}, (d, which) -> {
                        if (which == 0) {
                            nameVpn();
                        } else {
                            addTailscale();
                        }
                    })
                    .show());
        }

        /** Nothing to import: the Tailscale application is already set up on the console and the PC. */
        private void addTailscale() {
            try {
                Vpn.addTailscale(requireContext());
                showVpnNames();
                com.limelight.ui.Keys.on(new AlertDialog.Builder(requireContext())
                        .setTitle(Vpn.TAILSCALE)
                        .setMessage(Vpn.tailscaleInstalled(requireContext())
                                ? R.string.tailscale_added : R.string.tailscale_missing)
                        .setPositiveButton(android.R.string.ok, null)
                        .show());
            } catch (java.io.IOException e) {
                Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }

        private void nameVpn() {
            android.widget.EditText input = new android.widget.EditText(requireContext());
            input.setSingleLine();
            com.limelight.ui.Keys.on(new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.vpn_name)
                    .setView(input)
                    .setPositiveButton(R.string.vpn_choose_file, (d, w) -> {
                        vpnName = input.getText().toString().trim();
                        if (vpnName.isEmpty()) {
                            vpnName = "VPN";
                        }
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        startActivityForResult(intent, REQUEST_VPN_FILE);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show());
        }

        private void importVpn(Uri uri) {
            try (java.io.InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                Vpn.save(requireContext(), vpnName == null ? "VPN" : vpnName, in);
                showVpnNames();
                Intent consent = Vpn.consent(requireContext());
                if (consent != null) {
                    startActivityForResult(consent, REQUEST_VPN_CONSENT);
                }
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.vpn_bad_file, Toast.LENGTH_LONG).show();
            }
        }

        private void showJournal(Context context) {
            // Shown as it will be shared: without addresses nor PC names
            String report = com.limelight.utils.Journal.report(context);
            String log = report.substring(Math.max(0, report.length() - 20000));
            com.limelight.ui.Keys.on(new AlertDialog.Builder(context)
                    .setTitle("Journal")
                    .setMessage(log)
                    .setPositiveButton(R.string.journal_share, (d, w) -> com.limelight.utils.Journal.share(requireActivity()))
                    .setNeutralButton(R.string.journal_copy, (d, w) ->
                            ((android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE))
                                    .setPrimaryClip(android.content.ClipData.newPlainText("Journal", log)))
                    .setNegativeButton(R.string.journal_clear, (d, w) -> com.limelight.utils.Journal.clear())
                    .show());
        }

        private void pickExportFolder() {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_EXPORT_FOLDER);
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            if (requestCode == WALLPAPER_PICTURE) {
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    com.limelight.ui.Wallpaper.imported(requireActivity(), data.getData());
                }
                return;
            }
            if (requestCode == REQUEST_VPN_FILE) {
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    importVpn(data.getData());
                }
                return;
            }
            if (requestCode == REQUEST_EXPORT_FOLDER) {
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    Uri folder = data.getData();
                    getActivity().getContentResolver().takePersistableUriPermission(folder,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    PreferenceManager.getDefaultSharedPreferences(getActivity()).edit()
                            .putString(LauncherFileSync.PREF_FOLDER, folder.toString()).apply();
                }
                return;
            }
            super.onActivityResult(requestCode, resultCode, data);
            if (requestCode == READ_REQUEST_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = getPrefs().getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
                    SharedPreferences.Editor prefEditor = requireActivity().getSharedPreferences(name, Activity.MODE_PRIVATE).edit();
                    JSONObject object = new JSONObject(json);
                    Iterator it = object.keys();
                    prefEditor.clear();
                    while (it.hasNext()) {
                        String key = (String) it.next();// 获得key
                        String value = object.getString(key);// 获得value
                        prefEditor.putString(key, value);
                    }
                    prefEditor.apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_import_success), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (requestCode == READ_REQUEST_SPECIAL_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SharedPreferences.Editor prefEditor = getActivity().getSharedPreferences(GameMenu.PREF_NAME, Activity.MODE_PRIVATE).edit();
                    prefEditor.putString(GameMenu.KEY_NAME, json);
                    prefEditor.apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_import_success), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        }

        @Override
        public void onDisplayPreferenceDialog(@NonNull Preference preference) {
            if (preference instanceof ConfirmDeleteOscPreference) {
                DialogFragment dialogFragment = ConfirmDeleteOscPreference.DialogFragmentCompat.newInstance(preference.getKey());
                dialogFragment.setTargetFragment(this, 0);
                dialogFragment.show(getFragmentManager(), null);
            } else if (preference instanceof ConfirmDeleteKeyboardPreference) {
                DialogFragment dialogFragment = ConfirmDeleteKeyboardPreference.DialogFragmentCompat.newInstance(preference.getKey());
                dialogFragment.setTargetFragment(this, 0);
                dialogFragment.show(getFragmentManager(), null);
            } else super.onDisplayPreferenceDialog(preference);
            // The lists open their own window: the buttons go into it once it is up
            getFragmentManager().executePendingTransactions();
            for (androidx.fragment.app.Fragment shown : getFragmentManager().getFragments()) {
                if (shown instanceof DialogFragment) {
                    com.limelight.ui.Keys.on(((DialogFragment) shown).getDialog());
                }
            }
        }

        private File getJsonContent(Context context,File file){
            String name = getPrefs().getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
            SharedPreferences pref = context.getSharedPreferences(name, Activity.MODE_PRIVATE);
            Map<String,?> map = pref.getAll();
            File file1= new File(file,name+".json");
            String jsonStr=new Gson().toJson(map);
            if(!FileUriUtils.writerFileString(file1,jsonStr)){
                return null;
            }
            return file1;
        }

        //获取所有设置项配置文件
        private File getAllJsonData(File file){
            SharedPreferences pref = getPrefs();
            Map<String,?> map = pref.getAll();
            //获取适配电脑的数据库信息
//            List<ComputerDetails> map= new ComputerDatabaseManager(context).getAllComputers();
            File file1= new File(file,"allJSON.json");
            String jsonStr=new Gson().toJson(map);
            if(!FileUriUtils.writerFileString(file1,jsonStr)){
                return null;
            }
            return file1;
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

