package com.limelight.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.utils.PadMenu;

/**
 * Gamepads, Bluetooth, network and battery at the top right, for the pages
 * whose layout does not already hold them.
 */
public final class TopStatus extends LinearLayout implements InputManager.InputDeviceListener {
    private final TextView pads;

    private TopStatus(Activity activity) {
        super(activity);
        setId(R.id.topBar);
        setBackgroundResource(R.drawable.pill_group);
        inflate(activity, R.layout.top_status, this);
        pads = findViewById(R.id.padsButton);
        pads.setOnClickListener(v -> PadMenu.show(activity, v, this::count));
        findViewById(R.id.bluetoothButton).setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            } catch (android.content.ActivityNotFoundException ignored) {
                // No such screen on this device
            }
        });
        count();
    }

    /**
     * Puts the group over the page and moves the page below it. A page whose first line
     * is short (the tabs of the settings) keeps it beside the group on a wide screen.
     */
    public static void add(Activity activity, boolean beside) {
        View page = ((android.view.ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
        float dp = activity.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, Math.round(40 * dp), Gravity.TOP | Gravity.END);
        place.topMargin = Math.round(14 * dp);
        place.setMarginEnd(activity.getResources().getDimensionPixelSize(R.dimen.top_side));
        activity.addContentView(new TopStatus(activity), place);
        if (page != null) {
            boolean wide = activity.getResources().getConfiguration().screenWidthDp >= 720;
            page.setPadding(page.getPaddingLeft(), Math.round((beside && wide ? 12 : 62) * dp),
                    page.getPaddingRight(),
                    // the button hints at the bottom must not cover a scrolling list
                    beside ? Math.round(34 * dp) : page.getPaddingBottom());
        }
    }

    private void count() {
        int count = PadMenu.playing((Activity) getContext());
        pads.setText(String.valueOf(count));
        pads.setContentDescription(getContext().getString(R.string.row_pads, count));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ((InputManager) getContext().getSystemService(Context.INPUT_SERVICE))
                .registerInputDeviceListener(this, null);
        count();
    }

    @Override
    protected void onDetachedFromWindow() {
        ((InputManager) getContext().getSystemService(Context.INPUT_SERVICE))
                .unregisterInputDeviceListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onInputDeviceAdded(int deviceId) { count(); }
    @Override public void onInputDeviceRemoved(int deviceId) { count(); }
    @Override public void onInputDeviceChanged(int deviceId) {}
}
